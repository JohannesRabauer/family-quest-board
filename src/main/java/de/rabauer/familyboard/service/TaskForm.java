package de.rabauer.familyboard.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.List;

import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import de.rabauer.familyboard.model.RecurrenceRule;

/** The "new task" / "edit task" form. Recurrence fields are only honoured for parents. */
public class TaskForm {

    @RestForm
    public String title;

    @RestForm
    public String description;

    @RestForm
    public Long assigneeId;

    /** ISO date; empty means backlog. */
    @RestForm
    public String date;

    /** HH:mm; empty means no time. */
    @RestForm
    public String time;

    /** Optional length in minutes; empty or 0 means none. */
    @RestForm
    public Integer duration;

    @RestForm
    public Integer points;

    @RestForm
    public String emoji;

    /** NONE or a {@link RecurrenceRule} name. */
    @RestForm
    public String repeat;

    /** Weekdays 1 (Monday) to 7 (Sunday) for {@link RecurrenceRule#WEEKDAYS}. */
    @RestForm
    public List<Integer> days;

    @RestForm
    public Integer dayOfMonth;

    @RestForm
    public String endDate;

    /** The "duty" checkbox ({@code true} when ticked); see {@link #primaryFor}. */
    @RestForm
    public String primary;

    /** Sent by the form along with the checkbox, so an unticked box can be told from a missing one. */
    @RestForm
    public String primaryChoice;

    /** Photos chosen in the "new task" form (one-off tasks only). */
    @RestForm("photos")
    public List<FileUpload> photos;

    public String cleanTitle() {
        String t = title == null ? "" : title.strip();
        if (t.isEmpty()) {
            throw new BusinessException("error_title_required");
        }
        return t.length() > 200 ? t.substring(0, 200) : t;
    }

    public String cleanDescription() {
        return blankToNull(description, 2000);
    }

    public String cleanEmoji() {
        return blankToNull(emoji, 16);
    }

    public LocalDate parsedDate() {
        return parseDate(date);
    }

    public LocalDate parsedEndDate() {
        return parseDate(endDate);
    }

    public LocalTime parsedTime() {
        if (time == null || time.isBlank()) {
            return null;
        }
        try {
            return LocalTime.parse(time.strip());
        } catch (DateTimeParseException e) {
            throw new BusinessException("error_invalid_time");
        }
    }

    public Integer cleanDuration() {
        return cleanDuration(duration);
    }

    /** Minutes between 1 and 600, or {@code null} for "no length". */
    public static Integer cleanDuration(Integer minutes) {
        if (minutes == null || minutes <= 0) {
            return null;
        }
        return Math.min(minutes, 600);
    }

    /** Parents' tasks are duties unless the box was unticked; kids' own tasks never are. */
    public boolean primaryFor(boolean parent) {
        if (!parent) {
            return false;
        }
        return primaryChoice == null || "true".equals(primary);
    }

    public RecurrenceRule rule() {
        if (repeat == null || repeat.isBlank() || "NONE".equals(repeat)) {
            return null;
        }
        try {
            return RecurrenceRule.valueOf(repeat);
        } catch (IllegalArgumentException e) {
            throw new BusinessException("error_invalid_repeat");
        }
    }

    static LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.strip());
        } catch (DateTimeParseException e) {
            throw new BusinessException("error_invalid_date");
        }
    }

    public static String blankToNull(String value, int max) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.strip();
        return v.length() > max ? v.substring(0, max) : v;
    }
}
