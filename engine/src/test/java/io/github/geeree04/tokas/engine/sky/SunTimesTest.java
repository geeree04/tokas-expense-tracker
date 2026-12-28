package io.github.geeree04.tokas.engine.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SunTimesTest {

    /** The expected times come from a separate program, the Python library astral. */
    @ParameterizedTest
    @CsvSource({
        "2026-12-28, 05:31:14, 18:51:37",
        "2027-03-20, 06:13:49, 18:20:59",
        "2027-06-21, 06:44:36, 17:38:51",
        "2027-09-22, 06:00:16, 18:05:46",
        "2028-02-29, 06:07:31, 18:37:02",
    })
    void timesMatchAnotherCalculator(LocalDate day, LocalTime rise, LocalTime set) {
        SunTimes sun = SunTimes.on(day);

        assertEquals(rise.toSecondOfDay() / 60.0, sun.rise(), 1);
        assertEquals(set.toSecondOfDay() / 60.0, sun.set(), 1);
    }

    @Test
    void timesNeverJump() {
        LocalDate day = LocalDate.of(2026, 1, 1);
        SunTimes before = SunTimes.on(day);
        while (day.getYear() < 2060) {
            day = day.plusDays(1);
            SunTimes sun = SunTimes.on(day);
            assertTrue(Math.abs(sun.rise() - before.rise()) < 1.5, day.toString());
            assertTrue(Math.abs(sun.set() - before.set()) < 1.5, day.toString());
            before = sun;
        }
    }
}
