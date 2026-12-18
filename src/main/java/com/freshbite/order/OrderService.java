package com.freshbite.order;

import java.time.Clock;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.freshbite.cart.Cart;
import com.freshbite.cart.CartService;
import com.freshbite.common.AedFormat;
import com.freshbite.common.DubaiTime;
import com.freshbite.common.OrderNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.menu.MenuItem;
import com.freshbite.menu.MenuItemRepository;

/**
 * Placing an order and showing it (F3; FR-010 to FR-019a). Placing is one transaction: the dish
 * rows are locked, every line is checked on the locked rows, the order and its lines are saved
 * with copied names and prices, and the stock is reduced. The session cart is emptied only after
 * the transaction has committed, so a failure leaves the cart as it was (research.md R3, R4).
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

    public OrderService(CheckoutService checkoutService, CartService cartService, MenuItemRepository dishes,
            CustomerOrderRepository orders, Clock clock) {
        this.checkoutService = checkoutService;
        this.cartService = cartService;
        this.dishes = dishes;
        this.orders = orders;
        this.clock = clock;
    }

    /**
     * Places the order from the cart as it is now, with current database prices. Refusals change
     * nothing. The cart is emptied after the commit.
     *
     * @throws InvalidPaymentMethodException for a payment method other than CASH or CARD
     */
    @Transactional
    public PlaceOrderResult placeOrder(Cart cart, CheckoutForm form) {
        CheckoutService.Result checked = checkoutService.validate(form);
        if (checked.paymentMethod() == PaymentMethod.CARD) {
            // Change 1 (F3) takes cash only: the page offers no card choice and no card route
            // exists yet. Card payment arrives with F4 (Change 2).
            throw new InvalidPaymentMethodException();
        }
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

        emptyCartAfterCommit(cart);
        log.info("Order {} placed ({})", order.getOrderNumber(), order.getPaymentMethod());
        return new PlaceOrderResult.Placed(order.getPublicId(), order.getOrderNumber(),
                "/orders/" + order.getPublicId());
    }

    /**
     * The order behind a private link. A malformed id is refused before any database query, and
     * every unknown or malformed id gives the same "Order not found." (research.md R6).
     */
    @Transactional(readOnly = true)
    public OrderView view(String publicId) {
        if (publicId == null || !PUBLIC_ID.matcher(publicId).matches()) {
            throw new OrderNotFoundException();
        }
        CustomerOrder order = orders.findByPublicId(publicId).orElseThrow(OrderNotFoundException::new);
        List<OrderLineView> lines = order.getLines().stream()
                .map(line -> new OrderLineView(line.getItemName(), line.getQuantity(),
                        AedFormat.format(line.getUnitPrice()), AedFormat.format(line.lineTotal())))
                .toList();
        OrderStatus status = order.getStatus();
        return new OrderView(
                order.getPublicId(),
                order.getOrderNumber(),
                status.customerLabel(),
                status.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'),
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

    /** A random version 4 UUID (122 random bits from SecureRandom): the private link (R-8). */
    static String newPublicId() {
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
