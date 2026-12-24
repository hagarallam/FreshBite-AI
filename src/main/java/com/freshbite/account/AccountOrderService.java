package com.freshbite.account;

import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.freshbite.common.AedFormat;
import com.freshbite.common.DubaiTime;
import com.freshbite.common.OrderNotFoundException;
import com.freshbite.common.PageNumbers;
import com.freshbite.order.CustomerOrder;
import com.freshbite.order.CustomerOrderRepository;
import com.freshbite.order.OrderService;
import com.freshbite.order.OrderView;

/**
 * A customer's own orders (F7; research.md R10-R12). Only orders linked to the logged-in account
 * when they were placed are ever read: the account id is part of every query, so guest orders and
 * other customers' orders never appear.
 */
@Service
public class AccountOrderService {

    static final int PAGE_SIZE = 10;
    private static final Pattern ORDER_NUMBER = Pattern.compile("FB-[0-9]{4,9}");

    private final CustomerOrderRepository orders;

    public AccountOrderService(CustomerOrderRepository orders) {
        this.orders = orders;
    }

    /**
     * One page of "My orders", newest first. A page that is not a whole number, or is 0 or less, is
     * page 1; a page after the last is the last page. Three short queries whatever the page: the
     * count, the 10 orders of the page, then the item counts of those orders.
     */
    @Transactional(readOnly = true)
    public AccountOrdersPage list(long customerId, String pageText) {
        long count = orders.countByCustomerId(customerId);
        int totalPages = (int) Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
        int page = Math.min(PageNumbers.parse(pageText), totalPages);
        if (count == 0) {
            return new AccountOrdersPage(List.of(), page, totalPages);
        }
        List<CustomerOrder> found = orders.findByCustomerId(customerId, PageRequest.of(page - 1, PAGE_SIZE));
        Map<Long, Long> items = found.isEmpty() ? Map.of()
                : orders.itemCounts(found.stream().map(CustomerOrder::getId).toList()).stream()
                        .collect(Collectors.toMap(CustomerOrderRepository.ItemCount::getOrderId,
                                CustomerOrderRepository.ItemCount::getItems));
        List<AccountOrderRow> rows = found.stream()
                .map(order -> row(order, items.getOrDefault(order.getId(), 0L)))
                .toList();
        return new AccountOrdersPage(rows, page, totalPages);
    }

    /**
     * One of this customer's own orders (F7 FR-033, FR-034; research.md R11). The number must look
     * like {@code FB-0012} before any query; the only query asks for that number <em>and</em> this
     * account. Every miss (another customer's order, a guest order, an unknown number, any other
     * value) is the same {@link OrderNotFoundException}, so the answer never shows whether an order
     * exists.
     */
    @Transactional(readOnly = true)
    public OrderView owned(long customerId, String orderNumberText) {
        if (orderNumberText == null || !ORDER_NUMBER.matcher(orderNumberText).matches()) {
            throw new OrderNotFoundException();
        }
        CustomerOrder order = orders.findByOrderNumberAndCustomerId(orderNumberText, customerId)
                .orElseThrow(OrderNotFoundException::new);
        return OrderService.toView(order, CustomerStatusLabel.of(order));
    }

    static AccountOrderRow row(CustomerOrder order, long items) {
        return new AccountOrderRow(
                order.getOrderNumber(),
                DubaiTime.format(order.getCreatedAt()),
                items == 1 ? "1 item" : items + " items",
                AedFormat.format(order.getTotal()),
                CustomerStatusLabel.of(order),
                order.getStatus().cssClass(),
                order.isPaid() ? "Paid" : "Not paid");
    }
}
