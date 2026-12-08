package io.github.pati97084.ledger.standingorder;

import java.time.LocalDate;
import java.time.YearMonth;

/**
 * Payment dates for standing orders. Monthly orders remember the day of month they
 * started on (the anchor day): an order started on the 31st pays on the last day of
 * shorter months and returns to the 31st when the month allows it.
 */
public final class ScheduleCalculator {

    private ScheduleCalculator() {
    }

    public static LocalDate next(LocalDate current, StandingOrderFrequency frequency, int anchorDay) {
        return switch (frequency) {
            case DAILY -> current.plusDays(1);
            case WEEKLY -> current.plusWeeks(1);
            case MONTHLY -> {
                YearMonth month = YearMonth.from(current).plusMonths(1);
                yield month.atDay(Math.min(anchorDay, month.lengthOfMonth()));
            }
        };
    }

    /** The first scheduled date on or after {@code from}, continuing the schedule from {@code scheduled}. */
    public static LocalDate firstOnOrAfter(LocalDate scheduled, StandingOrderFrequency frequency, int anchorDay,
                                           LocalDate from) {
        LocalDate date = scheduled;
        while (date.isBefore(from)) {
            date = next(date, frequency, anchorDay);
        }
        return date;
    }
}
