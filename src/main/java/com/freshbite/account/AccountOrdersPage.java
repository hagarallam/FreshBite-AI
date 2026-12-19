package com.freshbite.account;

import java.util.List;

/** One page of "My orders" (F7 FR-030): up to 10 rows, the page number and the number of pages. */
public record AccountOrdersPage(List<AccountOrderRow> rows, int pageNumber, int totalPages) {

    public AccountOrdersPage {
        rows = List.copyOf(rows);
    }

    public boolean empty() {
        return rows.isEmpty();
    }

    public boolean hasPrevious() {
        return pageNumber > 1;
    }

    public boolean hasNext() {
        return pageNumber < totalPages;
    }

    /** "Page 2 of 3". */
    public String pageText() {
        return "Page " + pageNumber + " of " + totalPages;
    }
}
