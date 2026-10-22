package de.rabauer.familyboard.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.RecurrenceRule;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.model.TaskTemplate;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
class DayServiceTest {

    @Inject
    DayService days;

    @Inject
    TimeService time;

    @Test
    void recurringTasksAreCreatedOncePerMatchingDay() {
        LocalDate monday = time.today().plusWeeks(2).with(DayOfWeek.MONDAY);
        long templateId = QuarkusTransaction.requiringNew().call(() -> {
            AppUser kid = AppUser.findByEmail("kid@example.com").orElseThrow();
            TaskTemplate template = new TaskTemplate();
            template.title = "Piano practice";
            template.assignee = kid;
            template.creator = kid;
            template.points = 7;
            template.rule = RecurrenceRule.WEEKDAYS;
            template.daysMask = TaskTemplate.bit(DayOfWeek.MONDAY) | TaskTemplate.bit(DayOfWeek.WEDNESDAY);
            template.timeOfDay = LocalTime.of(18, 0);
            template.startDate = time.today();
            template.persist();
            return template.id;
        });
        days.invalidate();

        days.ensure(monday);
        days.prepare(monday);
        days.ensure(monday.plusDays(1));
        days.ensure(monday.plusDays(2));

        QuarkusTransaction.requiringNew().run(() -> {
            TaskTemplate template = TaskTemplate.findById(templateId);
            assertEquals(1, Task.count("template = ?1 and date = ?2", template, monday), "no duplicates");
            assertEquals(0, Task.count("template = ?1 and date = ?2", template, monday.plusDays(1)), "not on Tuesday");
            assertEquals(1, Task.count("template = ?1 and date = ?2", template, monday.plusDays(2)), "Wednesday");
            Task instance = Task.find("template = ?1 and date = ?2", template, monday).firstResult();
            assertEquals(7, instance.points);
            assertEquals(LocalTime.of(18, 0), instance.timeOfDay);
        });
    }

    @Test
    void unfinishedOneOffTasksRollOverButRecurringOnesDoNot() {
        LocalDate today = time.today();
        LocalDate yesterday = today.minusDays(1);
        long[] ids = QuarkusTransaction.requiringNew().call(() -> {
            AppUser kid = AppUser.findByEmail("kid2@example.com").orElseThrow();
            Task open = task(kid, "Read a book", yesterday, TaskStatus.TODO, null);
            Task done = task(kid, "Feed the cat", yesterday, TaskStatus.DONE, null);
            TaskTemplate template = new TaskTemplate();
            template.title = "Brush teeth";
            template.assignee = kid;
            template.creator = kid;
            template.rule = RecurrenceRule.DAILY;
            template.startDate = yesterday.minusDays(3);
            template.endDate = yesterday;
            template.persist();
            Task recurring = task(kid, "Brush teeth", yesterday, TaskStatus.TODO, template);
            return new long[] {open.id, done.id, recurring.id};
        });

        QuarkusTransaction.requiringNew().run(() -> days.rollOver(today));

        QuarkusTransaction.requiringNew().run(() -> {
            Task open = Task.findById(ids[0]);
            assertEquals(today, open.date);
            assertTrue(open.isOverdue());
            assertEquals(yesterday, ((Task) Task.findById(ids[1])).date);
            assertEquals(yesterday, ((Task) Task.findById(ids[2])).date);
        });
    }

    @Test
    void monthlyRuleUsesTheLastDayInShortMonths() {
        TaskTemplate template = new TaskTemplate();
        template.rule = RecurrenceRule.MONTHLY;
        template.dayOfMonth = 31;
        template.startDate = LocalDate.of(2026, 1, 1);
        assertTrue(template.matches(LocalDate.of(2026, 2, 28)));
        assertFalse(template.matches(LocalDate.of(2026, 2, 27)));
        assertTrue(template.matches(LocalDate.of(2026, 3, 31)));
        assertFalse(template.matches(LocalDate.of(2025, 12, 31)), "before start");
    }

    private static Task task(AppUser user, String title, LocalDate date, TaskStatus status, TaskTemplate template) {
        Task task = new Task();
        task.title = title;
        task.assignee = user;
        task.creator = user;
        task.date = date;
        task.originalDate = date;
        task.status = status;
        task.template = template;
        task.createdAt = java.time.Instant.now();
        task.persist();
        return task;
    }
}
