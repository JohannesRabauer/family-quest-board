package de.rabauer.familyboard.model;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** A recurring task; the day service turns it into one {@link Task} per matching day. */
@Entity
@Table(name = "task_template")
public class TaskTemplate extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public String title;
    public String description;

    @ManyToOne(optional = false)
    public AppUser assignee;

    @ManyToOne(optional = false)
    public AppUser creator;

    public int points;

    /** Instances are duties (see {@link Task#primary}). */
    @jakarta.persistence.Column(name = "is_primary")
    public boolean primary = true;

    @Enumerated(EnumType.STRING)
    public RecurrenceRule rule;

    /** Bit 0 = Monday ... bit 6 = Sunday; used by {@link RecurrenceRule#WEEKDAYS}. */
    public int daysMask;

    public Integer dayOfMonth;
    public LocalTime timeOfDay;
    public Integer durationMinutes;
    public LocalDate startDate;
    public LocalDate endDate;
    public String emoji;

    public static int bit(DayOfWeek day) {
        return 1 << (day.getValue() - 1);
    }

    public boolean matches(LocalDate date) {
        if (date.isBefore(startDate) || (endDate != null && date.isAfter(endDate))) {
            return false;
        }
        return switch (rule) {
            case DAILY -> true;
            case WEEKDAYS -> (daysMask & bit(date.getDayOfWeek())) != 0;
            case WEEKLY -> date.getDayOfWeek() == startDate.getDayOfWeek();
            case MONTHLY -> {
                int wanted = dayOfMonth == null ? startDate.getDayOfMonth() : dayOfMonth;
                yield date.getDayOfMonth() == Math.min(wanted, date.lengthOfMonth());
            }
        };
    }

    public List<DayOfWeek> days() {
        List<DayOfWeek> days = new ArrayList<>();
        for (DayOfWeek d : DayOfWeek.values()) {
            if ((daysMask & bit(d)) != 0) {
                days.add(d);
            }
        }
        return days;
    }

    public static List<TaskTemplate> listActiveOn(LocalDate date) {
        return list("startDate <= ?1 and (endDate is null or endDate >= ?1)", date);
    }

    public static List<TaskTemplate> listCurrent(LocalDate today) {
        return list("endDate is null or endDate >= ?1 order by assignee.displayName, timeOfDay", today);
    }
}
