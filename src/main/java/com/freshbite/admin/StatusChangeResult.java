package com.freshbite.admin;

/** What came of a staff status change or cancel (research.md R7). */
public sealed interface StatusChangeResult {

    /** The row as it is now, after the change or refusal. */
    StaffOrderRow row();

    /** The change was made. */
    record Changed(StaffOrderRow row) implements StatusChangeResult {
    }

    /** Nothing changed; {@code row} shows the current status. */
    record Refused(String message, StaffOrderRow row) implements StatusChangeResult {
    }
}
