package com.freshbite.admin;

/**
 * What staff asked for, after the From and To text was read (F8; specs/005-sales-reports
 * data-model.md "ReportRequest", research.md R3).
 *
 * @param range    the range to report on, or {@code null} when no figures may be shown
 * @param fromText the value to put back in the From field
 * @param toText   the value to put back in the To field
 * @param message  an F8 message to show under the date fields, or {@code null}
 */
public record ReportRequest(ReportRange range, String fromText, String toText, String message) {

    public boolean showsFigures() {
        return range != null;
    }

    /** A CSV is made only for a range that was read without any message (contract "Routes"). */
    public boolean acceptedForDownload() {
        return range != null && message == null;
    }
}
