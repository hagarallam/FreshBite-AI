package com.freshbite.admin;

import java.util.Map;

/** What came of a staff dish save (research.md R9): all saved, or nothing saved. */
public sealed interface DishUpdateResult {

    /** The dish as it is now. */
    record Saved(StaffDishView dish) implements DishUpdateResult {
    }

    /** Nothing was saved; the field errors (price, stock) and the typed values. */
    record Invalid(long dishId, Map<String, String> fieldErrors, String typedPrice, String typedStock,
            boolean typedVisible) implements DishUpdateResult {
    }
}
