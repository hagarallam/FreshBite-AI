package com.freshbite.admin;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

import com.freshbite.common.DubaiTime;

/**
 * A report range of whole Dubai days, From to To, both included (F8; specs/005-sales-reports
 * data-model.md "ReportRange", research.md R1). The rules that refuse a range typed by staff live
 * in {@link SalesReportService}; this record only refuses a From after To, which is a programming
 * error here.
 */
public record ReportRange(LocalDate from, LocalDate to) {

    public ReportRange {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        if (from.isAfter(to)) {
            throw new IllegalArgumentException("from must not be after to");
        }
    }

    /** Today and the 6 days before it (FR-004). */
    public static ReportRange lastSevenDays(LocalDate today) {
        return new ReportRange(today.minusDays(6), today);
    }

    /** The number of days, both ends included. */
    public long days() {
        return ChronoUnit.DAYS.between(from, to) + 1;
    }

    /** From at 00:00 Dubai time (included). */
    public Instant startInstant() {
        return from.atStartOfDay(DubaiTime.ZONE).toInstant();
    }

    /** The day after To at 00:00 Dubai time (not included), so the range is half-open. */
    public Instant endInstant() {
        return to.plusDays(1).atStartOfDay(DubaiTime.ZONE).toInstant();
    }

    /** Every day of the range, oldest first. */
    public List<LocalDate> dates() {
        return from.datesUntil(to.plusDays(1)).toList();
    }
}
