package io.github.geeree04.tokas.engine.sky;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZonedDateTime;

/**
 * What the sky looks like at one moment. The look goes from day to sunset to twilight to night, and
 * in the morning back the same way. Each part is 0 before it begins and 1 once it is complete.
 *
 * @param sunset how far the day has turned into the purple of the sunset
 * @param twilight how far the sunset has turned dark, with the first stars
 * @param night how far twilight has turned into full night
 * @param sunAcross where the sun is on its way, 0 at sunrise and 1 at sunset
 * @param sunHeight 0 at the horizon and 1 at midday; below the horizon it is -1
 */
public record Sky(double sunset, double twilight, double night, double sunAcross, double sunHeight) {

    public static Sky at(Instant now) {
        ZonedDateTime inMauritius = now.atZone(SunTimes.MAURITIUS);
        LocalTime time = inMauritius.toLocalTime();
        double minute = time.toSecondOfDay() / 60.0;
        SunTimes sun = SunTimes.on(inMauritius.toLocalDate());

        // Minutes of daylight between now and the nearest end of the day; below 0 it is dark.
        double daylight = Math.min(sun.set() - minute, minute - sun.rise());
        double across = (minute - sun.rise()) / (sun.set() - sun.rise());
        boolean up = across >= 0 && across <= 1;

        return new Sky(
                falling(daylight, 65, 20),
                falling(daylight, -5, -13),
                falling(daylight, -19, -25),
                clamp(across),
                up ? Math.pow(Math.sin(Math.PI * across), 0.6) : -1);
    }

    /** 0 while {@code value} is above {@code start}, then evenly up to 1 at {@code end}. */
    private static double falling(double value, double start, double end) {
        return clamp((start - value) / (start - end));
    }

    private static double clamp(double value) {
        return Math.max(0, Math.min(1, value));
    }
}
