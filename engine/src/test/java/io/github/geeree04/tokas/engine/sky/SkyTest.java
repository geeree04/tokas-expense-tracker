package io.github.geeree04.tokas.engine.sky;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;

class SkyTest {

    @Test
    void theFourPicturesAreAtTheRightTimes() {
        assertStage(0, 0, 0, at("14:00"));
        assertStage(1, 0, 0, at("18:40"));
        assertStage(1, 1, 0, at("19:08"));
        assertStage(1, 1, 1, at("21:00"));
    }

    @Test
    void theNightLastsPastMidnight() {
        assertStage(1, 1, 1, at("00:00"));
        assertStage(1, 1, 1, at("03:30"));
    }

    @Test
    void theMorningGoesTheSameWayBack() {
        assertStage(1, 1, 0, at("05:15"));
        assertStage(1, 0, 0, at("05:35"));
        assertStage(0, 0, 0, at("07:00"));
    }

    @Test
    void theSunCrossesTheSky() {
        assertTrue(at("06:00").sunAcross() < 0.1);
        assertEquals(1, at("12:11").sunHeight(), 0.001);
        assertTrue(at("18:50").sunAcross() > 0.99);
        assertTrue(at("18:50").sunHeight() < 0.1);
        assertEquals(-1, at("18:53").sunHeight());
    }

    @Test
    void theLookNeverJumps() {
        Sky before = at("00:00");
        for (int second = 10; second < 24 * 60 * 60; second += 10) {
            Sky sky = at(LocalTime.ofSecondOfDay(second).toString());
            assertEquals(before.sunset(), sky.sunset(), 0.03);
            assertEquals(before.twilight(), sky.twilight(), 0.03);
            assertEquals(before.night(), sky.night(), 0.03);
            assertTrue(sky.night() <= sky.twilight() && sky.twilight() <= sky.sunset());
            before = sky;
        }
    }

    private static Sky at(String time) {
        Instant now =
                LocalDate.of(2026, 12, 28)
                        .atTime(LocalTime.parse(time))
                        .atZone(SunTimes.MAURITIUS)
                        .toInstant();
        return Sky.at(now);
    }

    private static void assertStage(double sunset, double twilight, double night, Sky sky) {
        assertEquals(sunset, sky.sunset(), 0.001, "sunset");
        assertEquals(twilight, sky.twilight(), 0.001, "twilight");
        assertEquals(night, sky.night(), 0.001, "night");
    }
}
