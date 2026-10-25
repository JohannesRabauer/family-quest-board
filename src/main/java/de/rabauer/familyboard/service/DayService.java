package de.rabauer.familyboard.service;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jboss.logging.Logger;

import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskEvent;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.model.TaskTemplate;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.runtime.StartupEvent;
import io.quarkus.scheduler.Scheduled;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;

/**
 * Prepares a day's boards: creates the instances of recurring tasks and rolls unfinished one-off
 * tasks over to today. Runs nightly, on startup and whenever a board is opened; all steps are
 * idempotent.
 */
@ApplicationScoped
public class DayService {

    @Inject
    HistoryService history;

    private static final Logger LOG = Logger.getLogger(DayService.class);

    @Inject
    TimeService time;

    private final Set<LocalDate> prepared = ConcurrentHashMap.newKeySet();

    void onStart(@Observes @Priority(20) StartupEvent event) {
        prepare(time.today());
    }

    @Scheduled(cron = "5 0 0 * * ?", identity = "prepare-day")
    void nightly() {
        prepared.clear();
        prepare(time.today());
    }

    /** Makes sure the boards for {@code date} are complete. Past days are left as they were. */
    public void ensure(LocalDate date) {
        if (date.isBefore(time.today()) || prepared.contains(date)) {
            return;
        }
        prepare(date);
    }

    /** Forgets that a date was prepared, e.g. after a new recurring task was created. */
    public void invalidate() {
        prepared.clear();
    }

    synchronized void prepare(LocalDate date) {
        LocalDate today = time.today();
        if (date.isBefore(today)) {
            return;
        }
        int created = QuarkusTransaction.requiringNew().call(() -> generateRecurring(date));
        int rolled = date.equals(today) ? QuarkusTransaction.requiringNew().call(() -> rollOver(today)) : 0;
        prepared.add(date);
        if (created > 0 || rolled > 0) {
            LOG.infof("Prepared %s: %d recurring task(s) created, %d task(s) rolled over", date, created, rolled);
        }
    }

    int generateRecurring(LocalDate date) {
        int created = 0;
        for (TaskTemplate template : TaskTemplate.listActiveOn(date)) {
            if (!template.matches(date) || Task.count("template = ?1 and date = ?2", template, date) > 0) {
                continue;
            }
            Task task = new Task();
            task.template = template;
            task.title = template.title;
            task.description = template.description;
            task.assignee = template.assignee;
            task.creator = template.creator;
            task.date = date;
            task.originalDate = date;
            task.timeOfDay = template.timeOfDay;
            task.durationMinutes = template.durationMinutes;
            task.points = template.points;
            task.primary = template.primary;
            task.emoji = template.emoji;
            task.status = TaskStatus.TODO;
            task.sortOrder = template.timeOfDay == null ? 0 : template.timeOfDay.toSecondOfDay() / 60;
            task.createdAt = time.instant();
            task.notified = date.equals(time.today()) && template.timeOfDay != null
                    && !template.timeOfDay.isAfter(time.now());
            task.persist();
            history.record(task, null, TaskEvent.Type.CREATED, "recurring");
            created++;
        }
        return created;
    }

    /** Moves open one-off tasks from earlier days to today; recurring instances stay where they are. */
    int rollOver(LocalDate today) {
        List<Task> stale = Task.list("template is null and date < ?1 and status in ?2",
                today, List.of(TaskStatus.TODO, TaskStatus.DOING));
        for (Task task : stale) {
            if (task.originalDate == null) {
                task.originalDate = task.date;
            }
            task.date = today;
            task.notified = true;
        }
        return stale.size();
    }
}
