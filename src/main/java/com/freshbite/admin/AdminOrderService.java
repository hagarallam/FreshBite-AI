package com.freshbite.admin;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.common.AedFormat;
import com.freshbite.common.DubaiTime;
import com.freshbite.common.OrderNotFoundException;
import com.freshbite.common.UserMessages;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderLineView;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderStatus;
import com.freshbite.order.PaymentMethod;

/**
 * The staff side of orders (F5 US2, US3; research.md R5-R8, R14):
 * <ul>
 * <li>the list holds every cash order and every paid card order, newest first, 20 per page;</li>
 * <li>staff move an order one step along R-3, or cancel it before delivery, which returns its
 * stock (R-4). Each change is judged on the locked, current status, so two tabs or a double click
 * never act twice;</li>
 * <li>orders are named by their number ({@code FB-0007}), never by the plain id; any other shape,
 * an unknown number or an order that is not listed is "Order not found.".</li>
 * </ul>
 */
@Service
public class AdminOrderService {

    private static final Logger log = LoggerFactory.getLogger(AdminOrderService.class);

    static final int PAGE_SIZE = 20;
    private static final Pattern ORDER_NUMBER = Pattern.compile("FB-[0-9]{4,9}");
    private static final Pattern PAGE_TEXT = Pattern.compile("[0-9]{1,9}");

    private final CustomerOrderRepository orders;
    private final OrderService orderService;

    public AdminOrderService(CustomerOrderRepository orders, OrderService orderService) {
        this.orders = orders;
        this.orderService = orderService;
    }

    /**
     * One page of the list. A page that is not a number, or is 0 or less, is page 1; a page after
     * the last is the last page (spec edge cases).
     */
    @Transactional(readOnly = true)
    public StaffPage list(String pageText) {
        long count = orders.countStaffList();
        int totalPages = (int) Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.min(parsePage(pageText), totalPages);
        List<StaffOrderRow> rows = orders.findStaffList(PageRequest.of(page - 1, PAGE_SIZE)).stream()
                .map(AdminOrderService::row)
                .toList();
        return new StaffPage(rows, page, totalPages, count);
    }

    /** The number of listed orders; it only grows, so a higher count means new orders (research.md R5). */
    @Transactional(readOnly = true)
    public long countListed() {
        return orders.countStaffList();
    }

    @Transactional(readOnly = true)
    public StaffOrderDetails details(String orderNumber) {
        CustomerOrder order = listed(orderNumber, false);
        List<OrderLineView> lines = order.getLines().stream()
                .map(line -> new OrderLineView(line.getItemName(), line.getQuantity(),
                        AedFormat.format(line.getUnitPrice()), AedFormat.format(line.lineTotal())))
                .toList();
        return new StaffOrderDetails(row(order), order.getAddress(), lines, AedFormat.format(order.getTotal()));
    }

    /** The row of one listed order, for the cancel question page. */
    @Transactional(readOnly = true)
    public StaffOrderRow find(String orderNumber) {
        return row(listed(orderNumber, false));
    }

    /**
     * Moves an order one step on (NEW -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED). Any other
     * target, an unknown text or the same status is refused and nothing changes.
     */
    @Transactional
    public StatusChangeResult advance(String orderNumber, String targetText) {
        CustomerOrder order = listed(orderNumber, true);
        OrderStatus from = order.getStatus();
        Optional<OrderStatus> target = parseStatus(targetText);
        if (target.isEmpty() || !from.staffNext().equals(target)) {
            return new StatusChangeResult.Refused(UserMessages.STATUS_CHANGE_NOT_ALLOWED, row(order));
        }
        order.moveTo(target.get());
        log.info("Order {} {} -> {} by staff", order.getOrderNumber(), from, target.get());
        return new StatusChangeResult.Changed(row(order));
    }

    /** Cancels an undelivered order and returns its stock, capped at 10,000 (R-4). */
    @Transactional
    public StatusChangeResult cancel(String orderNumber) {
        CustomerOrder order = listed(orderNumber, true);
        OrderStatus from = order.getStatus();
        if (!from.staffCanCancel()) {
            return new StatusChangeResult.Refused(UserMessages.STATUS_CHANGE_NOT_ALLOWED, row(order));
        }
        orderService.cancelByStaff(order);
        log.info("Order {} {} -> {} by staff, stock returned", order.getOrderNumber(), from, OrderStatus.CANCELLED);
        return new StatusChangeResult.Changed(row(order));
    }

    /** True for the shape of an order number, {@code FB-} and 4 to 9 digits. */
    static boolean isOrderNumber(String value) {
        return value != null && ORDER_NUMBER.matcher(value).matches();
    }

    private CustomerOrder listed(String orderNumber, boolean lock) {
        if (!isOrderNumber(orderNumber)) {
            throw new OrderNotFoundException(); // checked before any query
        }
        Optional<CustomerOrder> found = lock ? orders.findByOrderNumberForUpdate(orderNumber)
                : orders.findByOrderNumber(orderNumber);
        return found.filter(AdminOrderService::isListed).orElseThrow(OrderNotFoundException::new);
    }

    /** The staff list: every cash order, and a card order once it is paid (FR-010). */
    static boolean isListed(CustomerOrder order) {
        return order.getPaymentMethod() == PaymentMethod.CASH || order.isPaid();
    }

    static int parsePage(String pageText) {
        if (pageText == null || !PAGE_TEXT.matcher(pageText.strip()).matches()) {
            return 1;
        }
        return Math.max(1, Integer.parseInt(pageText.strip()));
    }

    private static Optional<OrderStatus> parseStatus(String text) {
        if (text == null) {
            return Optional.empty();
        }
        for (OrderStatus status : OrderStatus.values()) {
            if (status.name().equals(text)) {
                return Optional.of(status);
            }
        }
        return Optional.empty();
    }

    static StaffOrderRow row(CustomerOrder order) {
        OrderStatus status = order.getStatus();
        Optional<OrderStatus> next = status.staffNext();
        return new StaffOrderRow(
                order.getOrderNumber(),
                DubaiTime.format(order.getCreatedAt()),
                order.getCustomerName(),
                order.getMobile(),
                AedFormat.format(order.getTotal()),
                order.getPaymentMethod().displayName(),
                order.isPaid(),
                status.name(),
                status.cssClass(),
                next.map(OrderStatus::name).orElse(null),
                next.map(OrderStatus::staffActionLabel).orElse(null),
                status.staffCanCancel());
    }
}
