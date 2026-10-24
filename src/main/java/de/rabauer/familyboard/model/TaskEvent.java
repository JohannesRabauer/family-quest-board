package de.rabauer.familyboard.model;

import java.time.Instant;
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

/** One entry in a task's history: who did what, and when. */
@Entity
@Table(name = "task_event")
public class TaskEvent extends PanacheEntityBase {

    public enum Type {
        CREATED,
        EDITED,
        MOVED,
        PLANNED,
        TIMER_STARTED,
        TIMER_PAUSED,
        TIMER_RESET,
        COMMENTED,
        PHOTO_ADDED,
        PHOTO_DELETED,
        APPROVED,
        SENT_BACK,
        SERIES_EDITED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne(optional = false)
    public Task task;

    /** {@code null} for things the app did by itself (e.g. a recurring task appearing). */
    @ManyToOne
    public AppUser actor;

    @Enumerated(EnumType.STRING)
    public Type type;

    /**
     * Machine-readable details: {@code TODO>DOING} for moves, the changed field names for edits,
     * an ISO date (or empty for the backlog) for planning, a text excerpt for comments, a file name
     * for photos.
     */
    public String detail;

    public Instant createdAt;

    /** For moves: the column before. */
    public String from() {
        return detail != null && detail.contains(">") ? detail.substring(0, detail.indexOf('>')) : "";
    }

    /** For moves: the column after. */
    public String to() {
        return detail != null && detail.contains(">") ? detail.substring(detail.indexOf('>') + 1) : "";
    }

    /** For edits: the changed fields. */
    public List<String> fields() {
        return detail == null || detail.isBlank() ? List.of() : List.of(detail.split(","));
    }

    public static List<TaskEvent> listFor(Task task) {
        return list("task = ?1 order by createdAt desc, id desc", task);
    }
}
