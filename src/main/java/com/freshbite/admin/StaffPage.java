package com.freshbite.admin;

import java.util.List;

/**
 * One page of the staff order list (research.md R5, R6). {@code seenCount} is the number of listed
 * orders when the page was built; the new-orders check compares against it.
 */
public record StaffPage(List<StaffOrderRow> rows, int pageNumber, int totalPages, long seenCount) {

    public boolean empty() {
        return rows.isEmpty();
    }

    public boolean hasPrevious() {
        return pageNumber > 1;
    }

    public boolean hasNext() {
        return pageNumber < totalPages;
    }
}
