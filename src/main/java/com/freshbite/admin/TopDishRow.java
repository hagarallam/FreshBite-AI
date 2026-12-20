package com.freshbite.admin;

import java.math.BigDecimal;

import com.freshbite.common.AedFormat;

/**
 * One of the top 10 dishes (F8 FR-017 to FR-020; specs/005-sales-reports data-model.md
 * "TopDishRow"). {@code dishId} is used only for grouping: it is never shown or exported.
 */
public record TopDishRow(int rank, long dishId, String name, long quantity, BigDecimal revenue) {

    public String revenueText() {
        return AedFormat.format(revenue);
    }
}
