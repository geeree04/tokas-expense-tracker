package io.github.geeree04.tokas.engine.sky;

import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Sunrise and sunset in Port Louis, worked out from the date alone. It needs no internet and no
 * location. The formulas are those of NOAA's solar calculator.
 *
 * @param rise minutes after midnight, Mauritius time
 * @param set minutes after midnight, Mauritius time
 */
public record SunTimes(double rise, double set) {

    /** Mauritius has no summer time, so this zone is always four hours ahead of UTC. */
    public static final ZoneId MAURITIUS = ZoneId.of("Indian/Mauritius");

    private static final double LATITUDE = Math.toRadians(-20.16);
    private static final double LONGITUDE = 57.50;
    private static final double HOURS_AHEAD_OF_UTC = 4;

    /** The sun's upper edge touches the horizon, bent light in the air included. */
    private static final double HORIZON = Math.toRadians(-0.833);

    private static final double EPOCH_AS_JULIAN_DAY = 2440587.5;
    private static final double YEAR_2000_AS_JULIAN_DAY = 2451545;
    private static final double DAYS_IN_A_CENTURY = 36525;

    public static SunTimes on(LocalDate day) {
        return new SunTimes(minuteAtHorizon(day, -1), minuteAtHorizon(day, 1));
    }

    private static double minuteAtHorizon(LocalDate day, int direction) {
        // The sun moves a little during the day, so the answer is used to improve itself.
        double minute = 720;
        for (int i = 0; i < 4; i++) {
            Sun sun = Sun.at(day, minute);
            double hourAngle =
                    Math.acos(
                            (Math.sin(HORIZON) - Math.sin(LATITUDE) * Math.sin(sun.declination()))
                                    / (Math.cos(LATITUDE) * Math.cos(sun.declination())));
            double noon = 720 - 4 * LONGITUDE - sun.equationOfTime() + HOURS_AHEAD_OF_UTC * 60;
            minute = noon + direction * 4 * Math.toDegrees(hourAngle);
        }
        return minute;
    }

    /**
     * @param declination how far north of the equator the sun stands, in radians
     * @param equationOfTime how many minutes a sundial is ahead of a clock
     */
    private record Sun(double declination, double equationOfTime) {

        static Sun at(LocalDate day, double minute) {
            double julianDay =
                    day.toEpochDay() + EPOCH_AS_JULIAN_DAY + (minute / 60 - HOURS_AHEAD_OF_UTC) / 24;
            double t = (julianDay - YEAR_2000_AS_JULIAN_DAY) / DAYS_IN_A_CENTURY;

            double meanLongitude =
                    Math.toRadians((280.46646 + t * (36000.76983 + t * 0.0003032)) % 360);
            double anomaly = Math.toRadians(357.52911 + t * (35999.05029 - 0.0001537 * t));
            double eccentricity = 0.016708634 - t * 0.000042037;
            double centre =
                    Math.toRadians(
                            Math.sin(anomaly) * (1.914602 - t * 0.004817)
                                    + Math.sin(2 * anomaly) * (0.019993 - 0.000101 * t)
                                    + Math.sin(3 * anomaly) * 0.000289);
            double moonNode = Math.toRadians(125.04 - 1934.136 * t);
            double longitude =
                    meanLongitude
                            + centre
                            - Math.toRadians(0.00569 + 0.00478 * Math.sin(moonNode));
            double tilt =
                    Math.toRadians(23.4392911 - 0.0130042 * t + 0.00256 * Math.cos(moonNode));

            double y = Math.pow(Math.tan(tilt / 2), 2);
            double equationOfTime =
                    4
                            * Math.toDegrees(
                                    y * Math.sin(2 * meanLongitude)
                                            - 2 * eccentricity * Math.sin(anomaly)
                                            + 4
                                                    * eccentricity
                                                    * y
                                                    * Math.sin(anomaly)
                                                    * Math.cos(2 * meanLongitude)
                                            - 0.5 * y * y * Math.sin(4 * meanLongitude)
                                            - 1.25
                                                    * eccentricity
                                                    * eccentricity
                                                    * Math.sin(2 * anomaly));
            return new Sun(Math.asin(Math.sin(tilt) * Math.sin(longitude)), equationOfTime);
        }
    }
}
