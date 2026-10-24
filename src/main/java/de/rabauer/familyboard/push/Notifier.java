package de.rabauer.familyboard.push;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import de.rabauer.familyboard.i18n.AppMessages;
import de.rabauer.familyboard.i18n.Messages;
import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.service.TimeService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.scheduler.Scheduled;
import io.quarkus.scheduler.Scheduled.ConcurrentExecution;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** Push reminders: one when a task's time is reached, and an optional morning summary. */
@ApplicationScoped
public class Notifier {

    private static final List<TaskStatus> OPEN = List.of(TaskStatus.TODO, TaskStatus.DOING);

    @Inject
    PushService push;

    @Inject
    TimeService time;


    @Scheduled(every = "60s", delay = 30, delayUnit = java.util.concurrent.TimeUnit.SECONDS,
            concurrentExecution = ConcurrentExecution.SKIP, identity = "due-reminders")
    void sendDueReminders() {
        LocalDate today = time.today();
        LocalTime now = time.now();
        List<Task> due = QuarkusTransaction.requiringNew().call(() -> {
            List<Task> tasks = Task.list("date = ?1 and timeOfDay <= ?2 and notified = false and status in ?3", today, now, OPEN);
            tasks.forEach(task -> {
                task.notified = true;
                task.assignee.displayName.length(); // load assignee before the transaction ends
            });
            return tasks;
        });
        for (Task task : due) {
            AppMessages msg = Messages.of(task.assignee.locale);
            String title = (task.emoji == null ? "⏰ " : task.emoji + " ") + task.title;
            push.send(task.assignee, title, msg.push_due_body(Messages.time(task.timeOfDay)), "/board");
        }
    }

    /** "Time is up" for task timers, so kids get it even when the app is in the background. */
    @Scheduled(every = "15s", delay = 20, delayUnit = java.util.concurrent.TimeUnit.SECONDS,
            concurrentExecution = ConcurrentExecution.SKIP, identity = "timer-alarms")
    void sendTimerAlarms() {
        java.time.Instant now = time.instant();
        List<Task> finished = QuarkusTransaction.requiringNew().call(() -> {
            List<Task> tasks = Task.listTimersToAnnounce().stream()
                    .filter(task -> !task.timerEndsAt().isAfter(now))
                    .toList();
            tasks.forEach(task -> {
                task.timerNotified = true;
                task.assignee.displayName.length(); // load assignee before the transaction ends
            });
            return tasks;
        });
        for (Task task : finished) {
            AppMessages msg = Messages.of(task.assignee.locale);
            String title = "⏰ " + msg.timer_up() + " " + (task.emoji == null ? "" : task.emoji + " ") + task.title;
            push.send(task.assignee, title, msg.push_timer_body(), "/tasks/" + task.id);
        }
    }

    @Scheduled(cron = "${family.push.morning-cron:0 0 7 * * ?}", identity = "morning-summary")
    void sendMorningSummary() {
        LocalDate today = time.today();
        record Summary(AppUser user, long open) {
        }
        List<Summary> summaries = QuarkusTransaction.requiringNew().call(() -> AppUser.listActive().stream()
                .filter(user -> user.morningSummary)
                .map(user -> new Summary(user, Task.count("assignee = ?1 and date = ?2 and status in ?3", user, today, OPEN)))
                .filter(summary -> summary.open() > 0)
                .toList());
        for (Summary summary : summaries) {
            AppMessages msg = Messages.of(summary.user().locale);
            push.send(summary.user(), msg.push_morning_title(summary.user().displayName),
                    msg.push_morning_body((int) summary.open()), "/board");
        }
    }
}
