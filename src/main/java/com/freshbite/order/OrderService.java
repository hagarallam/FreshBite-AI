package com.freshbite.order;

import java.time.Clock;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionAspectSupport;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.freshbite.account.CustomerAccount;
import com.freshbite.account.CustomerAccountRepository;
import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.common.AedFormat;
import com.freshbite.common.DubaiTime;
import com.freshbite.common.OrderNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;
import com.freshbite.payment.CheckoutSession;
import com.freshbite.payment.PaymentGateway;
import com.freshbite.payment.PaymentUnavailableException;

/**
 * Placing an order and showing it (F3; FR-010 to FR-019a). Placing is one transaction: the dish
 * rows are locked, every line is checked on the locked rows, the order and its lines are saved
 * with copied names and prices, and the stock is reduced. The session cart is emptied only after
 * the transaction has committed, so a failure leaves the cart as it was (research.md R3, R4).
 * Since C-4 (006 US4) every order belongs to a customer account: without one nothing is placed.
 * Since C-5 (US5) the order copies the account's name and mobile, and may save the checked address
 * as the account's default address when it has none, in the same transaction.
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    /** A canonical, lower-case UUID: the only shape of a private order link (R-8, research.md R6). */
    private static final Pattern PUBLIC_ID =
            Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private final CheckoutService checkoutService;
    private final CartService cartService;
    private final MenuItemRepository dishes;
    private final CustomerOrderRepository orders;
    private final Clock clock;
    private final PaymentGateway gateway;
    private final CustomerAccountRepository accounts;

    /** The most portions a dish can have (R-4): returned stock never goes above it. */
    static final int MAX_STOCK = 10_000;

    public OrderService(CheckoutService checkoutService, CartService cartService, MenuItemRepository dishes,
            CustomerOrderRepository orders, Clock clock, PaymentGateway gateway, CustomerAccountRepository accounts) {
        this.accounts = accounts;
        this.checkoutService = checkoutService;
        this.cartService = cartService;
        this.dishes = dishes;
        this.orders = orders;
        this.clock = clock;
        this.gateway = gateway;
    }

    /**
     * Places the order from the cart as it is now, with current database prices, for the logged-in
     * customer: the order is linked to the account in the same transaction (F6 FR-023). The
     * account's own details are never changed by checkout. Refusals change nothing. The cart is
     * emptied after the commit.
     *
     * <p>Login required (US4, C-4; research.md R3): without an account ({@code customerId} null, or
     * the account no longer exists) the answer is {@link PlaceOrderResult.LoginRequired}, before any
     * check, lock or write. SecurityConfig already keeps visitors out; this is the second check.
     *
     * <p>Card (F4): the same transaction, but the order starts AWAITING_PAYMENT and the payment
     * session is opened <em>inside</em> it. If the provider cannot be reached, everything rolls
     * back: no order, no stock change, the cart kept (FR-029, research.md R5).
     *
     * @param baseUrl this site's address for the payment return and cancel links (card only)
     * @param customerId the logged-in account; null means not logged in
     * @throws InvalidPaymentMethodException for a payment method other than CASH or CARD
     */
    @Transactional
    public PlaceOrderResult placeOrder(Cart cart, CheckoutForm form, String baseUrl, Long customerId) {
        if (customerId == null) {
            return new PlaceOrderResult.LoginRequired(); // nothing checked, locked or written
        }
        // Name and mobile come from the account as it is now (US5, C-5). When the address may be saved
        // as the default, the row is locked, so of two orders racing only the first saves it (R4).
        Optional<CustomerAccount> found = form.isSaveAddress() ? accounts.findByIdForUpdate(customerId)
                : accounts.findById(customerId);
        if (found.isEmpty()) {
            return new PlaceOrderResult.LoginRequired();
        }
        CustomerAccount account = found.get();
        CheckoutService.Result checked = checkoutService.validate(form, account);
        Map<Long, Integer> lines = cart.lines();
        // Lock the dish rows (id order) and check every line on the locked values (FR-011, FR-012, FR-012a).
        Map<Long, MenuItem> locked = new HashMap<>();
        if (!lines.isEmpty()) {
            for (MenuItem dish : dishes.findAllByIdInForUpdate(lines.keySet())) {
                locked.put(dish.getId(), dish);
            }
        }
        if (locked.isEmpty()) {
            CheckoutErrors errors = new CheckoutErrors();
            errors.cartIsEmpty(UserMessages.CART_EMPTY);
            return new PlaceOrderResult.Refused(errors);
        }
        CheckoutErrors errors = checked.errors();

        for (Map.Entry<Long, Integer> line : lines.entrySet()) {
            MenuItem dish = locked.get(line.getKey());
            if (dish == null) {
                continue; // dishes are never deleted in version 1; the cart page does not show such a line either
            }
            if (!dish.isActive() || dish.getStock() <= 0) {
                errors.line(dish.getId(), UserMessages.noLongerAvailable(dish.getName()));
            } else if (line.getValue() > dish.getStock()) {
                errors.line(dish.getId(), UserMessages.onlyNLeft(dish.getStock()));
            }
        }
        if (errors.any()) {
            return new PlaceOrderResult.Refused(errors); // nothing was written
        }

        CheckoutDetails details = checked.details();
        OrderStatus firstStatus = details.paymentMethod() == PaymentMethod.CASH ? OrderStatus.NEW
                : OrderStatus.AWAITING_PAYMENT;
        CustomerOrder order = new CustomerOrder(newPublicId(), details.name(), details.mobile(), details.address(),
                details.paymentMethod(), firstStatus, clock.instant());
        order.linkToCustomer(customerId);
        for (Map.Entry<Long, Integer> line : lines.entrySet()) {
            MenuItem dish = locked.get(line.getKey());
            if (dish == null) {
                continue;
            }
            int quantity = line.getValue();
            order.addLine(dish.getId(), dish.getName(), dish.getPrice(), quantity); // copies (R-5)
            dish.setStock(dish.getStock() - quantity);                             // never below 0: checked above
        }
        orders.saveAndFlush(order);
        order.assignOrderNumber();
        if (form.isSaveAddress()) {
            // Same transaction as the order: a rollback below (card provider down) saves nothing either.
            account.setDefaultAddressIfMissing(details.address());
        }

        String next = "/orders/" + order.getPublicId();
        if (order.getPaymentMethod() == PaymentMethod.CARD) {
            CheckoutSession payment;
            try {
                payment = gateway.createCheckout(order, baseUrl);
            } catch (PaymentUnavailableException e) {
                // Undo the order, its lines and the stock change; the cart is not touched.
                TransactionAspectSupport.currentTransactionStatus().setRollbackOnly();
                log.info("Card order refused: payment provider unavailable");
                return new PlaceOrderResult.CardUnavailable(UserMessages.CARD_UNAVAILABLE);
            }
            order.setStripeSessionId(payment.sessionId());
            next = payment.redirectUrl();
        }

        emptyCartAfterCommit(cart);
        log.info("Order {} placed ({})", order.getOrderNumber(), order.getPaymentMethod());
        return new PlaceOrderResult.Placed(order.getPublicId(), order.getOrderNumber(), next,
                order.getPaymentMethod() == PaymentMethod.CARD);
    }

    /**
     * Cancels an unpaid card order and returns its portions to stock (R-4; data-model.md "Changes
     * to menu_item.stock"). The dish rows are locked in id order, the same order as placing, so
     * the two never wait for each other in a circle. Stock is returned even for a dish hidden in
     * the meantime, never above 10,000. Must run inside the caller's transaction, with the order
     * row already locked.
     *
     * @return the order's lines (dish id → quantity), for putting them back into the cart (FR-030)
     * @throws IllegalStateException unless the order is AWAITING_PAYMENT
     */
    @Transactional
    public Map<Long, Integer> cancel(CustomerOrder order) {
        if (order.getStatus() != OrderStatus.AWAITING_PAYMENT) {
            throw new IllegalStateException("Only an order waiting for payment can be cancelled here");
        }
        Map<Long, Integer> returned = returnStock(order);
        order.moveTo(OrderStatus.CANCELLED);
        log.info("Order {} cancelled, stock returned", order.getOrderNumber());
        return returned;
    }

    /**
     * Staff cancel an undelivered order (F5, R-4): its stock goes back and it becomes CANCELLED. Runs
     * in the caller's transaction, which has already locked the order row (research.md R7).
     *
     * @throws IllegalStateException if the order cannot be cancelled by staff
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Map<Long, Integer> cancelByStaff(CustomerOrder lockedOrder) {
        if (!lockedOrder.getStatus().staffCanCancel()) {
            throw new IllegalStateException("Staff cannot cancel an order in status " + lockedOrder.getStatus());
        }
        Map<Long, Integer> returned = returnStock(lockedOrder);
        lockedOrder.moveTo(OrderStatus.CANCELLED);
        return returned;
    }

    /**
     * Adds an order's quantities back to its dishes, capped at 10,000 (R-4). The dish rows are
     * locked in id order, the same order {@code placeOrder} uses, so the two never wait on each
     * other in a circle. Hidden dishes get their stock back and stay hidden.
     */
    Map<Long, Integer> returnStock(CustomerOrder order) {
        Map<Long, Integer> returned = new LinkedHashMap<>();
        for (OrderLine line : order.getLines()) {
            returned.merge(line.getMenuItemId(), line.getQuantity(), Integer::sum);
        }
        if (!returned.isEmpty()) {
            for (MenuItem dish : dishes.findAllByIdInForUpdate(returned.keySet())) {
                dish.setStock(Math.min(MAX_STOCK, dish.getStock() + returned.get(dish.getId())));
            }
        }
        return returned;
    }

    /**
     * The order behind a private link. A malformed id is refused before any database query, and
     * every unknown or malformed id gives the same "Order not found." (research.md R6).
     */
    @Transactional(readOnly = true)
    public OrderView view(String publicId) {
        if (!isPublicId(publicId)) {
            throw new OrderNotFoundException();
        }
        CustomerOrder order = orders.findByPublicId(publicId).orElseThrow(OrderNotFoundException::new);
        return toView(order, order.getStatus().customerLabel());
    }

    /**
     * An order as the order pages show it, with the given status label: the plain 002 label on the
     * private-link page, the F7 label (e.g. "Payment failed") in the customer's account.
     * Call inside a transaction: it reads the order's lines.
     */
    public static OrderView toView(CustomerOrder order, String statusLabel) {
        List<OrderLineView> lines = order.getLines().stream()
                .map(line -> new OrderLineView(line.getItemName(), line.getQuantity(),
                        AedFormat.format(line.getUnitPrice()), AedFormat.format(line.lineTotal())))
                .toList();
        OrderStatus status = order.getStatus();
        return new OrderView(
                order.getPublicId(),
                order.getOrderNumber(),
                statusLabel,
                status.cssClass(),
                status == OrderStatus.AWAITING_PAYMENT,
                status == OrderStatus.CANCELLED,
                status == OrderStatus.NEW,
                order.getPaymentMethod().displayName(),
                order.isPaid(),
                DubaiTime.format(order.getCreatedAt()),
                lines,
                AedFormat.format(order.getTotal()),
                order.getCustomerName(),
                order.getMobile(),
                order.getAddress());
    }

    /** True for a canonical, lower-case UUID: the only shape of a private order link (research.md R6). */
    public static boolean isPublicId(String value) {
        return value != null && PUBLIC_ID.matcher(value).matches();
    }

    /** A random version 4 UUID (122 random bits from SecureRandom): the private link (R-8). */
    public static String newPublicId() {
        return UUID.randomUUID().toString();
    }

    private void emptyCartAfterCommit(Cart cart) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cartService.empty(cart);
                }
            });
        } else {
            cartService.empty(cart);
        }
    }
}
