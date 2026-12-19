package com.freshbite.admin;

/** Lets tests in other packages clear the shared staff lock (one guard per application context). */
public final class StaffGuardAccess {

    private StaffGuardAccess() {
    }

    public static void reset(StaffLoginGuard guard) {
        guard.reset();
    }
}
