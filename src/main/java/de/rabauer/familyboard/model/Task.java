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
