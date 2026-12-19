package com.freshbite.common;

import java.util.regex.Pattern;

/**
 * Page numbers typed in an address ({@code ?page=}): anything that is not a whole number, 0 or
 * negative is page 1 (F5 FR edge cases, F7). Callers cap it at the last page.
 */
public final class PageNumbers {

    private static final Pattern PAGE_TEXT = Pattern.compile("[0-9]{1,9}");

    private PageNumbers() {
    }

    public static int parse(String pageText) {
        if (pageText == null || !PAGE_TEXT.matcher(pageText.strip()).matches()) {
            return 1;
        }
        return Math.max(1, Integer.parseInt(pageText.strip()));
    }
}
