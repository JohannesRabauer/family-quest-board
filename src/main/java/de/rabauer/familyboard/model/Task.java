package de.rabauer.familyboard.model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "task")
public class Task extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne
    public TaskTemplate template;

    public String title;
    public String description;

    @ManyToOne(optional = false)
    public AppUser assignee;

    @ManyToOne(optional = false)
    public AppUser creator;

    /** The board this task is on; {@code null} means backlog. */
    @Column(name = "task_date")
    public LocalDate date;

    /** The date the task was first planned for; differs from {@link #date} after a rollover. */
    public LocalDate originalDate;

    public LocalTime timeOfDay;

    /** Optional length in minutes; together with {@link #startedAt} it drives the countdown. */
    public Integer durationMinutes;

    /** When the task last moved to Doing; {@code null} while it is not being worked on. */
    public Instant startedAt;

    /** The "time is up" push for the current timer was sent. */
    public boolean timerNotified;

    public int points;

    @Enumerated(EnumType.STRING)
    public TaskStatus status = TaskStatus.TODO;

    public int sortOrder;
    public String emoji;
    public boolean notified;
    public Instant createdAt;
    public Instant completedAt;

    @ManyToOne
    public AppUser approvedBy;

    public boolean isOverdue() {
        return date != null && originalDate != null && originalDate.isBefore(date) && status.isOpen();
    }

    public boolean hasDuration() {
        return durationMinutes != null && durationMinutes > 0;
    }

    public long durationSeconds() {
        return hasDuration() ? durationMinutes * 60L : 0;
    }

    /** Seconds left on the running timer (never negative), or {@code null} when no timer runs. */
    public Long remainingSeconds(Instant now) {
        Instant end = timerEndsAt();
        return end == null ? null : Math.max(0, end.getEpochSecond() - now.getEpochSecond());
    }

    /** When the running timer ends, or {@code null} when no timer runs. */
    public Instant timerEndsAt() {
        if (!hasDuration() || startedAt == null || status != TaskStatus.DOING) {
            return null;
        }
        return startedAt.plusSeconds(durationSeconds());
    }

    public static List<Task> listTimersToAnnounce() {
        return list("status = ?1 and durationMinutes > 0 and startedAt is not null and timerNotified = false", TaskStatus.DOING);
    }

    public boolean isRecurring() {
        return template != null;
    }

    public boolean isAwaitingApproval() {
        return status == TaskStatus.DONE && assignee.isChild();
    }

    public static List<Task> listForBoard(AppUser user, LocalDate date) {
        return list("assignee = ?1 and date = ?2 order by sortOrder, timeOfDay, id", user, date);
    }

    public static List<Task> listBacklog(AppUser user) {
        return list("assignee = ?1 and date is null and status in ?2 order by createdAt",
                user, List.of(TaskStatus.TODO, TaskStatus.DOING));
    }

    public static List<Task> listAwaitingApproval() {
        return list("status = ?1 and assignee.role = ?2 order by completedAt", TaskStatus.DONE, Role.CHILD);
    }
}
