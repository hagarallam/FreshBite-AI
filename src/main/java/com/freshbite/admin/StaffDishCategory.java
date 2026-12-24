package com.freshbite.admin;

import java.util.List;

/** One category section of the staff dishes page (Mains, Sandwiches, Desserts, Drinks). */
public record StaffDishCategory(String name, List<StaffDishView> dishes) {
}
