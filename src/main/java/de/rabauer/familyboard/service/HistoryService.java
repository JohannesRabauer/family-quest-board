package de.rabauer.familyboard.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskEvent;
import de.rabauer.familyboard.model.TaskStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** Writes a task's history. Called inside the transaction that makes the change. */
@ApplicationScoped
public class HistoryService {

    @Inject
    TimeService time;

    public void record(Task task, AppUser actor, TaskEvent.Type type, String detail) {
        TaskEvent event = new TaskEvent();
        event.task = task;
        event.actor = actor;
        event.type = type;
        event.detail = detail == null ? null : (detail.length() > 500 ? detail.substring(0, 500) : detail);
        event.createdAt = time.instant();
        event.persist();
    }

    public void record(Task task, AppUser actor, TaskEvent.Type type) {
        record(task, actor, type, null);
    }

    /** A move between columns; nothing is written when the column did not change. */
    public void moved(Task task, AppUser actor, TaskStatus before) {
        if (before != task.status) {
            record(task, actor, TaskEvent.Type.MOVED, before.name() + ">" + task.status.name());
        }
    }

    /** What a task looked like before an edit, to tell which fields changed. */
    public record Snapshot(String title, String description, Long assigneeId, Object date, Object time, Integer duration,
            int points, String emoji, boolean primary) {

        public static Snapshot of(Task t) {
            return new Snapshot(t.title, t.description, t.assignee.id, t.date, t.timeOfDay, t.durationMinutes, t.points, t.emoji,
                    t.primary);
        }

        /** Names of the fields that differ, as used by the history's texts. */
        public List<String> changes(Snapshot after) {
            List<String> fields = new ArrayList<>();
            if (!Objects.equals(title, after.title)) {
                fields.add("title");
            }
            if (!Objects.equals(description, after.description)) {
                fields.add("description");
            }
            if (!Objects.equals(assigneeId, after.assigneeId)) {
                fields.add("assignee");
            }
            if (!Objects.equals(date, after.date)) {
                fields.add("date");
            }
            if (!Objects.equals(time, after.time)) {
                fields.add("time");
            }
            if (!Objects.equals(duration, after.duration)) {
                fields.add("duration");
            }
            if (points != after.points) {
                fields.add("points");
            }
            if (!Objects.equals(emoji, after.emoji)) {
                fields.add("emoji");
            }
            if (primary != after.primary) {
                fields.add("primary");
            }
            return fields;
        }
    }
}
