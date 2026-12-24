package com.freshbite.admin;

import java.util.List;

import com.freshbite.order.OrderLineView;

/** One order with everything the kitchen needs to deliver it (F5 FR-014; "Order details"). */
public record StaffOrderDetails(StaffOrderRow row, String address, List<OrderLineView> lines, String totalText) {
}
