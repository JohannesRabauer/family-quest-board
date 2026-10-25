package de.rabauer.familyboard.push;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.RecurrenceRule;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.model.TaskTemplate;
import de.rabauer.familyboard.service.BusinessException;
import de.rabauer.familyboard.service.DayService;
import de.rabauer.familyboard.service.TaskForm;
import de.rabauer.familyboard.service.TaskService;
import de.rabauer.familyboard.service.TimeService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/** Task length rules, the server-side "time is up" push and how timers start and restart. */
@QuarkusTest
class TimerAlarmTest {

    @Inject
    Notifier notifier;

    @Inject
    TaskService tasks;

    @Inject
    DayService days;

    @Inject
    TimeService time;

    @Test
    void pushIsSentOnceWhenTimeIsUpAndAgainAfterARestart() {
        long running = doingTask(10, 5 * 60);
        long finished = doingTask(10, 11 * 60);
        long noLength = doingTask(null, 60 * 60);

        notifier.sendTimerAlarms();
        assertFalse(task(running).timerNotified, "still running");
        assertTrue(task(finished).timerNotified, "time is up");
        assertFalse(task(noLength).timerNotified, "no timer at all");

        // Only once ...
        QuarkusTransaction.requiringNew().run(() -> Task.<Task>findById(finished).title = "changed");
        notifier.sendTimerAlarms();
        assertTrue(task(finished).timerNotified);

        // ... until the timer is reset (stopped, full time) and started again.
        tasks.resetTimer(finished, kid());
        Task reset = task(finished);
        assertFalse(reset.timerNotified);
        assertNull(reset.startedAt, "a reset timer is stopped");
        assertEquals(600L, reset.remainingSeconds(time.instant()));
        tasks.startTimer(finished, kid());
        assertTrue(task(finished).startedAt.isAfter(Instant.now().minusSeconds(5)));
        notifier.sendTimerAlarms();
        assertFalse(task(finished).timerNotified, "full time again");
    }

    @Test
    void changingTheLengthAllowsANewAlarm() {
        long id = doingTask(10, 11 * 60);
        notifier.sendTimerAlarms();
        assertTrue(task(id).timerNotified);

        TaskForm form = new TaskForm();
        form.title = task(id).title;
        form.date = time.today().toString();
        form.duration = 20;
        form.assigneeId = kid().id;
        tasks.update(id, form, parent());
        assertFalse(task(id).timerNotified);
        assertEquals(9 * 60, task(id).remainingSeconds(time.instant()), 2);
    }

    @Test
    void timerIsIndependentOfTheTasksColumn() {
        long id = doingTask(10, 0);
        tasks.resetTimer(id, kid());
        tasks.move(id, TaskStatus.TODO, java.util.List.of(), kid());
        tasks.step(id, TaskStatus.DOING, kid());
        assertNull(task(id).startedAt, "starting the task does not start the timer");

        tasks.startTimer(id, parent());
        assertTrue(task(id).isTimerRunning(), "parents can run a kid's timer");
        tasks.move(id, TaskStatus.TODO, java.util.List.of(), kid());
        assertTrue(task(id).isTimerRunning(), "moving the card does not stop it");
        tasks.step(id, TaskStatus.DOING, kid());
        tasks.step(id, TaskStatus.DONE, kid());
        assertTrue(task(id).isTimerRunning(), "finishing the task does not stop it");
        assertThrows(RuntimeException.class, () -> tasks.pauseTimer(id, kid2()), "not your task");

        // Running out does not finish the task either.
        QuarkusTransaction.requiringNew().run(() -> {
            Task task = Task.findById(id);
            task.status = TaskStatus.DOING;
            task.startedAt = task.startedAt.minusSeconds(3600);
        });
        notifier.sendTimerAlarms();
        assertEquals(TaskStatus.DOING, task(id).status);
        assertEquals(0L, task(id).remainingSeconds(time.instant()));
    }

    @Test
    void pauseKeepsTheTimeUsedAndStartContinues() {
        long id = doingTask(10, 4 * 60);
        tasks.pauseTimer(id, kid());
        Task paused = task(id);
        assertNull(paused.startedAt);
        assertTrue(paused.isTimerPaused());
        assertEquals(6 * 60, paused.remainingSeconds(time.instant()), 2);
        assertEquals(6 * 60, task(id).remainingSeconds(time.instant().plusSeconds(3600)), 2, "a paused timer does not run");

        tasks.startTimer(id, kid());
        assertTrue(task(id).isTimerRunning());
        assertEquals(6 * 60, task(id).remainingSeconds(time.instant()), 2, "continues where it stopped");
        assertEquals(task(id).startedAt.plusSeconds(6 * 60), task(id).timerEndsAt());

        // A timer that ran out starts again from the full length.
        QuarkusTransaction.requiringNew().run(() -> Task.<Task>findById(id).startedAt = Task.<Task>findById(id).startedAt.minusSeconds(3600));
        tasks.pauseTimer(id, kid());
        assertEquals(0L, task(id).remainingSeconds(time.instant()));
        tasks.startTimer(id, kid());
        assertEquals(600, task(id).remainingSeconds(time.instant()), 2);

        long noLength = doingTask(null, 0);
        assertThrows(BusinessException.class, () -> tasks.startTimer(noLength, kid()));
    }

    @Test
    void lengthIsCleanedUp() {
        assertNull(TaskForm.cleanDuration(null));
        assertNull(TaskForm.cleanDuration(0));
        assertNull(TaskForm.cleanDuration(-5));
        assertEquals(Integer.valueOf(1), TaskForm.cleanDuration(1));
        assertEquals(Integer.valueOf(600), TaskForm.cleanDuration(9999));
    }

    @Test
    void recurringTasksAndChoresPassTheirLengthOn() {
        LocalDate day = time.today().plusDays(40);
        String title = "Üben " + UUID.randomUUID();
        QuarkusTransaction.requiringNew().run(() -> {
            TaskTemplate template = new TaskTemplate();
            template.title = title;
            template.assignee = kid();
            template.creator = parent();
            template.rule = RecurrenceRule.DAILY;
            template.durationMinutes = 25;
            template.startDate = day;
            template.endDate = day;
            template.persist();
        });
        days.invalidate();
        days.ensure(day);
        Task instance = QuarkusTransaction.requiringNew().call(() -> Task.<Task>find("title", title).firstResult());
        assertEquals(Integer.valueOf(25), instance.durationMinutes);

        long choreId = QuarkusTransaction.requiringNew().call(() -> {
            Chore chore = new Chore();
            chore.title = "Chore " + UUID.randomUUID();
            chore.points = 3;
            chore.durationMinutes = 12;
            chore.persist();
            return chore.id;
        });
        Task picked = QuarkusTransaction.requiringNew().call(
                () -> tasks.createFromChore(de.rabauer.familyboard.model.Chore.findById(choreId), kid(), kid()));
        assertEquals(Integer.valueOf(12), task(picked.id).durationMinutes);
    }

    @Test
    void customSymbolsAreKeptButLimited() {
        TaskForm form = new TaskForm();
        form.title = "Symbol " + UUID.randomUUID();
        form.emoji = "  🧑‍🚀 ";
        Task created = tasks.create(form, kid());
        assertEquals("🧑‍🚀", task(created.id).emoji);
        form.title = "Symbol " + UUID.randomUUID();
        form.emoji = "x".repeat(40);
        assertEquals(16, task(tasks.create(form, kid()).id).emoji.length());
    }

    /** A kid's task in Doing, started {@code secondsAgo}, with an optional length. */
    private long doingTask(Integer minutes, long secondsAgo) {
        return QuarkusTransaction.requiringNew().call(() -> {
            AppUser kid = kid();
            Task task = new Task();
            task.title = "Timer " + UUID.randomUUID();
            task.assignee = kid;
            task.creator = kid;
            task.date = time.today();
            task.originalDate = task.date;
            task.status = TaskStatus.DOING;
            task.durationMinutes = minutes;
            task.startedAt = time.instant().minusSeconds(secondsAgo);
            task.createdAt = time.instant();
            task.persist();
            return task.id;
        });
    }

    private static Task task(long id) {
        return QuarkusTransaction.requiringNew().call(() -> Task.<Task>findById(id));
    }

    private static AppUser kid() {
        return QuarkusTransaction.requiringNew().call(() -> AppUser.findByEmail("kid@example.com").orElseThrow());
    }

    private static AppUser kid2() {
        return QuarkusTransaction.requiringNew().call(() -> AppUser.findByEmail("kid2@example.com").orElseThrow());
    }

    private static AppUser parent() {
        return QuarkusTransaction.requiringNew().call(() -> AppUser.findByEmail("parent@example.com").orElseThrow());
    }
}
