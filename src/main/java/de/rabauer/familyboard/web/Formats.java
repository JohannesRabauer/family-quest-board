package de.rabauer.familyboard.web;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

import de.rabauer.familyboard.service.TimeService;
import io.quarkus.qute.TemplateExtension;

/** Locale-aware date and time formatting for templates, e.g. {@code {date.longDate(loc)}}. */
@TemplateExtension
public class Formats {

    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    static String longDate(LocalDate date, Locale locale) {
        String pattern = "en".equals(locale.getLanguage()) ? "EEEE, MMMM d" : "EEEE, d. MMMM";
        return date.format(DateTimeFormatter.ofPattern(pattern, locale));
    }

    static String shortDate(LocalDate date, Locale locale) {
        String pattern = "en".equals(locale.getLanguage()) ? "EEE, MMM d" : "EEE, d. MMM";
        return date.format(DateTimeFormatter.ofPattern(pattern, locale));
    }

    static String dateTime(Instant instant, Locale locale) {
        String pattern = "en".equals(locale.getLanguage()) ? "MMM d, h:mm a" : "d. MMM, HH:mm";
        return DateTimeFormatter.ofPattern(pattern, locale).withZone(TimeService.zone()).format(instant);
    }

    static String hm(LocalTime time) {
        return time.format(HM);
    }

    static String dayName(DayOfWeek day, Locale locale) {
        return day.getDisplayName(TextStyle.SHORT, locale);
    }

    static String weekday(LocalDate date, Locale locale) {
        return date.getDayOfWeek().getDisplayName(TextStyle.FULL, locale);
    }

    /** How far {@code value} is towards {@code total}, 0 to 100. */
    static int percentOf(Integer value, Integer total) {
        return total == null || total <= 0 ? 100 : Math.max(0, Math.min(100, value * 100 / total));
    }

    static int number(DayOfWeek day) {
        return day.getValue();
    }
}
