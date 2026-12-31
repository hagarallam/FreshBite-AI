package com.freshbite.admin;

/** What happened to an add-dish form (specs/008 contracts/admin-dish-routes.md "Add a dish"). */
public sealed interface AddDishResult {

    /** The dish was saved: staff see "[name] added." on Dishes. */
    record Added(long dishId, String name) implements AddDishResult {
    }

    /** Something was wrong: nothing was saved, and the form is shown again with its messages. */
    record Invalid(NewDishForm form) implements AddDishResult {
    }
}
