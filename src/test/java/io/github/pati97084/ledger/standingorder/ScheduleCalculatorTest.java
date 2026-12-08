package io.github.pati97084.ledger.standingorder;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class ScheduleCalculatorTest {

    @ParameterizedTest(name = "{0} {1} (anchor {2}) -> {3}")
    @CsvSource({
            "2027-03-10, DAILY,   10, 2027-03-11",
            "2027-12-31, DAILY,   31, 2028-01-01",
            "2027-03-10, WEEKLY,  10, 2027-03-17",
            "2027-03-29, WEEKLY,  29, 2027-04-05",
            "2027-03-15, MONTHLY, 15, 2027-04-15",
            "2027-12-15, MONTHLY, 15, 2028-01-15",
            // end of month: clamp to the last day, then return to the anchor day
            "2027-01-31, MONTHLY, 31, 2027-02-28",
            "2027-02-28, MONTHLY, 31, 2027-03-31",
            "2027-03-31, MONTHLY, 31, 2027-04-30",
            "2028-01-30, MONTHLY, 30, 2028-02-29",
            "2028-02-29, MONTHLY, 30, 2028-03-30"
    })
    void nextDate(LocalDate current, StandingOrderFrequency frequency, int anchorDay, LocalDate expected) {
        assertThat(ScheduleCalculator.next(current, frequency, anchorDay)).isEqualTo(expected);
    }

    @Test
    void firstOnOrAfterSkipsMissedDates() {
        LocalDate scheduled = LocalDate.of(2027, 1, 31);

        assertThat(ScheduleCalculator.firstOnOrAfter(scheduled, StandingOrderFrequency.MONTHLY, 31,
                LocalDate.of(2027, 4, 2)))
                .isEqualTo(LocalDate.of(2027, 4, 30));
        assertThat(ScheduleCalculator.firstOnOrAfter(scheduled, StandingOrderFrequency.WEEKLY, 31,
                LocalDate.of(2027, 1, 31)))
                .isEqualTo(scheduled);
        assertThat(ScheduleCalculator.firstOnOrAfter(scheduled, StandingOrderFrequency.WEEKLY, 31,
                LocalDate.of(2027, 2, 1)))
                .isEqualTo(LocalDate.of(2027, 2, 7));
    }
}
