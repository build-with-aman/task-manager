package util;

import java.time.LocalDate;

/**
 * Validates strict YYYY-MM-DD calendar dates, including leap years and month lengths.
 */
public final class DateValidator {

    private DateValidator() {
    }

    /**
     * Returns true if the given year is a Gregorian leap year.
     */
    public static boolean isLeapYear(int year) {
        return (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0);
    }

    /**
     * Returns the number of days in the specified month of the given year.
     */
    public static int daysInMonth(int year, int month) {
        return switch (month) {
            case 1, 3, 5, 7, 8, 10, 12 -> 31;
            case 4, 6, 9, 11 -> 30;
            case 2 -> isLeapYear(year) ? 29 : 28;
            default -> throw new IllegalArgumentException("Month must be between 1 and 12");
        };
    }

    /**
     * Parses a strict YYYY-MM-DD date string into a {@link LocalDate}.
     *
     * @param dateStr date string to validate
     * @return parsed {@link LocalDate}
     * @throws IllegalArgumentException if format or calendar date is invalid
     */
    public static LocalDate parseIsoDate(String dateStr) {
        if (dateStr == null || !dateStr.matches("\\d{4}-\\d{2}-\\d{2}")) {
            throw new IllegalArgumentException("must be in YYYY-MM-DD format");
        }
        int year = Integer.parseInt(dateStr.substring(0, 4));
        int month = Integer.parseInt(dateStr.substring(5, 7));
        int day = Integer.parseInt(dateStr.substring(8, 10));

        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("month must be between 01 and 12");
        }
        int maxDays = daysInMonth(year, month);
        if (day < 1 || day > maxDays) {
            throw new IllegalArgumentException("day " + day + " is invalid for " + year + "-" + String.format("%02d", month));
        }
        return LocalDate.of(year, month, day);
    }
}
