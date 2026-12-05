package parser;

import util.DateValidator;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline deterministic {@link TaskParser} implemented with plain Java string operations.
 */
public class RuleBasedTaskParser implements TaskParser {

    private static final Pattern ISO_DATE_PATTERN = Pattern.compile("\\b(\\d{4}-\\d{2}-\\d{2})\\b");
    private static final Pattern ORDINAL_DAY_PATTERN = Pattern.compile("\\b(\\d{1,2})(?:st|nd|rd|th)\\b");

    @Override
    public ParsedTask parse(String text, String today) {
        if (text == null || text.isBlank()) {
            return new ParsedTask("", "", null, null);
        }

        LocalDate baseDate = DateValidator.parseIsoDate(today);
        String trimmed = text.trim();
        String lower = trimmed.toLowerCase(Locale.ROOT);

        String recurrence = detectRecurrence(lower);
        String dueDate = detectDueDate(trimmed, lower, baseDate);
        String title = extractTitle(trimmed);

        return new ParsedTask(title, trimmed, dueDate, recurrence);
    }

    private static String detectRecurrence(String lower) {
        if (lower.contains("every month") || lower.contains("monthly")) {
            return "MONTHLY";
        }
        if (lower.contains("every week") || lower.contains("weekly")) {
            return "WEEKLY";
        }
        if (lower.contains("every day") || lower.contains("daily")) {
            return "DAILY";
        }
        if (lower.contains("every year") || lower.contains("yearly") || lower.contains("annually")) {
            return "YEARLY";
        }
        return null;
    }

    private static String detectDueDate(String original, String lower, LocalDate baseDate) {
        Matcher isoMatcher = ISO_DATE_PATTERN.matcher(original);
        if (isoMatcher.find()) {
            return isoMatcher.group(1);
        }
        if (lower.contains("tomorrow")) {
            return baseDate.plusDays(1).toString();
        }
        if (lower.contains("today")) {
            return baseDate.toString();
        }
        if (lower.contains("next week")) {
            return baseDate.plusWeeks(1).toString();
        }

        DayOfWeek targetDay = detectWeekday(lower);
        if (targetDay != null) {
            int daysAhead = targetDay.getValue() - baseDate.getDayOfWeek().getValue();
            if (daysAhead <= 0) {
                daysAhead += 7;
            }
            return baseDate.plusDays(daysAhead).toString();
        }

        Matcher ordinalMatcher = ORDINAL_DAY_PATTERN.matcher(lower);
        if (ordinalMatcher.find()) {
            int targetDayOfMonth = Integer.parseInt(ordinalMatcher.group(1));
            if (targetDayOfMonth >= 1 && targetDayOfMonth <= 31) {
                return nextOccurrenceOfDayOfMonth(baseDate, targetDayOfMonth).toString();
            }
        }
        return null;
    }

    private static LocalDate nextOccurrenceOfDayOfMonth(LocalDate baseDate, int dayOfMonth) {
        int clampedThisMonth = Math.min(dayOfMonth, baseDate.lengthOfMonth());
        LocalDate candidate = baseDate.withDayOfMonth(clampedThisMonth);
        if (candidate.isBefore(baseDate)) {
            LocalDate nextMonth = baseDate.plusMonths(1);
            int clampedNextMonth = Math.min(dayOfMonth, nextMonth.lengthOfMonth());
            candidate = nextMonth.withDayOfMonth(clampedNextMonth);
        }
        return candidate;
    }

    private static DayOfWeek detectWeekday(String lower) {
        if (lower.contains("monday")) return DayOfWeek.MONDAY;
        if (lower.contains("tuesday")) return DayOfWeek.TUESDAY;
        if (lower.contains("wednesday")) return DayOfWeek.WEDNESDAY;
        if (lower.contains("thursday")) return DayOfWeek.THURSDAY;
        if (lower.contains("friday")) return DayOfWeek.FRIDAY;
        if (lower.contains("saturday")) return DayOfWeek.SATURDAY;
        if (lower.contains("sunday")) return DayOfWeek.SUNDAY;
        return null;
    }

    private static String extractTitle(String original) {
        String cleaned = original
                .replaceAll("(?i)^(?:please\\s+)?(?:remind me to|remember to|i need to|need to|todo:\\s*)\\s+", "")
                .trim();

        String previous;
        do {
            previous = cleaned;
            cleaned = cleaned
                    .replaceAll("(?i)\\s+on\\s+the\\s+\\d{1,2}(?:st|nd|rd|th)(?:\\s+of\\s+every\\s+month)?\\s*$", "")
                    .replaceAll("(?i)\\s+(?:every\\s+(?:day|week|month|year)|daily|weekly|monthly|yearly)\\s*$", "")
                    .replaceAll("(?i)\\s+(?:today|tomorrow|next\\s+week|next\\s+(?:mon|tues|wednes|thurs|fri|satur|sun)day)\\s*$", "")
                    .replaceAll("(?i)\\s+(?:by|on)\\s+\\d{4}-\\d{2}-\\d{2}\\s*$", "")
                    .trim();
        } while (!cleaned.equals(previous));

        if (cleaned.endsWith(".") || cleaned.endsWith("!")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1).trim();
        }
        if (cleaned.isEmpty()) {
            cleaned = original;
        }
        return Character.toUpperCase(cleaned.charAt(0)) + cleaned.substring(1);
    }
}
