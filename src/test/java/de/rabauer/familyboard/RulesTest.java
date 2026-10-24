package de.rabauer.familyboard;

import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.KID2;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.as;
import static de.rabauer.familyboard.TestSupport.userId;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.PointEntry;
import de.rabauer.familyboard.model.RecurrenceRule;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskEvent;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.model.TaskTemplate;
import de.rabauer.familyboard.service.DayService;
import de.rabauer.familyboard.service.PointsService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/** Who may do what, points that last one day, editing recurring tasks, and the task history. */
@QuarkusTest
class RulesTest {

    @Inject
    PointsService points;

    @Inject
    DayService days;

    static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

    @Test
    void kidsOnlyWorkOnTheirOwnTasks() {
        long others = task(PARENT, KID2, 10);
        // On another kid's task: no moving, no comments, no photos, no editing, no deleting.
        as(KID).header("Accept", "application/json").post("/tasks/" + others + "/advance").then().statusCode(422);
        as(KID).formParam("text", "Hallo").post("/tasks/" + others + "/comments").then().statusCode(422);
        as(KID).header("Accept", "application/json").multiPart("photos", "x.jpg", TestImages.jpeg(40, 40), "image/jpeg")
                .post("/tasks/" + others + "/photos").then().statusCode(422);
        as(KID).get("/tasks/" + others + "/edit").then().statusCode(422);
        as(KID).post("/tasks/" + others + "/delete").then().statusCode(422);
        as(KID).get("/tasks/" + others).then().statusCode(200)
                .body(not(containsString("comment-form"))).body(not(containsString("data-photo-upload")))
                .body(not(containsString("/edit\"")));

        // On their own task (even one a parent created): move, timer, comment, photos - but not edit.
        long own = task(PARENT, KID, 10);
        as(KID).header("Accept", "application/json").post("/tasks/" + own + "/advance").then().statusCode(200);
        as(KID).formParam("text", "Mache ich gleich").post("/tasks/" + own + "/comments").then().statusCode(303);
        as(KID).header("Accept", "application/json").multiPart("photos", "y.jpg", TestImages.jpeg(40, 40), "image/jpeg")
                .post("/tasks/" + own + "/photos").then().statusCode(200);
        as(KID).get("/tasks/" + own + "/edit").then().statusCode(422);
        as(KID).get("/tasks/" + own).then().statusCode(200)
                .body(containsString("comment-form")).body(not(containsString("/edit\"")));

        // The new-task form has no "for whom" and no points for kids.
        as(KID).get("/tasks/new").then().statusCode(200)
                .body(not(containsString("name=\"assigneeId\""))).body(not(containsString("name=\"points\"")));
        // Recurring tasks are for parents only.
        String title = "Kind-Serie " + UUID.randomUUID();
        as(KID).formParam("title", title).formParam("repeat", "DAILY").formParam("date", today()).post("/tasks").then().statusCode(303);
        assertEquals(0L, QuarkusTransaction.requiringNew().call(() -> TaskTemplate.count("title", title)));
        assertEquals(0, find(title).points);
    }

    @Test
    void pointsAreOnlyValidOnTheirDay() {
        String email = "punkte-" + UUID.randomUUID() + "@example.com";
        as(PARENT).formParam("email", email).formParam("displayName", "Punkte").formParam("role", "CHILD")
                .formParam("color", "#fcc419").post("/admin/users").then().statusCode(303);
        long id = userId(email);
        as(PARENT).formParam("userId", id).formParam("delta", 30).formParam("note", "heute").post("/points/adjust").then().statusCode(303);
        assertEquals(30, balance(email));

        // Yesterday's points are gone today.
        QuarkusTransaction.requiringNew().run(() -> PointEntry.update("validOn = ?1 where user.id = ?2", LocalDate.now(ZONE).minusDays(1), id));
        assertEquals(0, balance(email));
        as(email).get("/points").then().statusCode(200).body(containsString("big-number\">0<"));
        as(email).get("/shop").then().statusCode(200).body(containsString("Du hast heute 0 Punkte"));

        // An approved task counts for the day it was approved.
        long task = task(PARENT, email, 12);
        as(email).header("Accept", "application/json").post("/tasks/" + task + "/advance").then().statusCode(200);
        as(email).header("Accept", "application/json").post("/tasks/" + task + "/advance").then().statusCode(200);
        as(PARENT).post("/tasks/" + task + "/approve").then().statusCode(303);
        assertEquals(12, balance(email));
        // The history still lists everything.
        as(PARENT).get("/points?user=" + id).then().statusCode(200).body(containsString("heute"));
    }

    @Test
    void parentsEditARecurringTaskAndItsUpcomingDays() {
        String title = "Gitarre üben " + UUID.randomUUID();
        as(PARENT).formParam("title", title).formParam("assigneeId", userId(KID)).formParam("points", 5)
                .formParam("repeat", "DAILY").formParam("date", today()).post("/tasks").then().statusCode(303);
        long templateId = QuarkusTransaction.requiringNew().call(() -> TaskTemplate.<TaskTemplate>find("title", title).firstResult().id);
        LocalDate in2 = LocalDate.now(ZONE).plusDays(2);
        LocalDate in3 = LocalDate.now(ZONE).plusDays(3);
        days.ensure(in2);
        days.ensure(in3);
        // A day that was already started keeps its old values.
        long started = instance(templateId, in2);
        as(KID).header("Accept", "application/json").post("/tasks/" + started + "/advance").then().statusCode(200);

        as(KID).get("/tasks/series/" + templateId + "/edit").then().statusCode(403);
        as(PARENT).get("/tasks/series/" + templateId + "/edit").then().statusCode(200)
                .body(containsString(title)).body(containsString("value=\"DAILY\" selected"));

        int weekday = in3.getDayOfWeek().getValue();
        as(PARENT).contentType("application/x-www-form-urlencoded; charset=UTF-8").formParam("title", title + " (neu)").formParam("assigneeId", userId(KID2)).formParam("points", 8)
                .formParam("duration", 20).formParam("emoji", "🎸").formParam("repeat", "WEEKDAYS").formParam("days", weekday)
                .post("/tasks/series/" + templateId).then().statusCode(303);

        TaskTemplate template = QuarkusTransaction.requiringNew().call(() -> {
            TaskTemplate t = TaskTemplate.findById(templateId);
            t.assignee.id.longValue();
            return t;
        });
        assertEquals(RecurrenceRule.WEEKDAYS, template.rule);
        assertEquals(8, template.points);
        assertEquals(userId(KID2), template.assignee.id);

        Task future = QuarkusTransaction.requiringNew().call(() -> {
            Task t = Task.findById(instance(templateId, in3));
            t.assignee.id.longValue();
            return t;
        });
        assertEquals(title + " (neu)", future.title);
        assertEquals(8, future.points);
        assertEquals(Integer.valueOf(20), future.durationMinutes);
        assertEquals("🎸", future.emoji);
        assertEquals(userId(KID2), future.assignee.id);
        Task kept = QuarkusTransaction.requiringNew().call(() -> Task.<Task>findById(started));
        assertEquals(title, kept.title, "started days stay as they were");
        assertEquals(TaskStatus.DOING, kept.status);
        assertTrue(events(future.id).stream().anyMatch(e -> e.type == TaskEvent.Type.SERIES_EDITED));
    }

    @Test
    void historyRecordsWhoDidWhat() {
        long id = task(PARENT, KID, 10);
        as(PARENT).formParam("title", "Umbenannt " + id).formParam("assigneeId", userId(KID)).formParam("points", 15)
                .formParam("date", today()).post("/tasks/" + id).then().statusCode(303);
        as(KID).header("Accept", "application/json").post("/tasks/" + id + "/advance").then().statusCode(200);
        as(KID).header("Accept", "application/json").post("/tasks/" + id + "/back").then().statusCode(200);
        as(KID).formParam("text", "Hilfe!").post("/tasks/" + id + "/comments").then().statusCode(303);
        as(KID).formParam("date", "").post("/tasks/" + id + "/plan").then().statusCode(303);

        List<TaskEvent> events = events(id);
        List<TaskEvent.Type> types = events.stream().map(e -> e.type).toList();
        assertEquals(List.of(TaskEvent.Type.PLANNED, TaskEvent.Type.COMMENTED, TaskEvent.Type.MOVED, TaskEvent.Type.MOVED,
                TaskEvent.Type.EDITED, TaskEvent.Type.CREATED), types, "newest first");
        assertEquals("title,points", events.get(4).detail);
        assertEquals("TODO>DOING", events.get(3).detail);
        assertEquals("DOING>TODO", events.get(2).detail);
        assertEquals("Hilfe!", events.get(1).detail);
        assertEquals("Kid", events.get(0).actor.displayName);

        as(KID2).get("/tasks/" + id + "/history").then().statusCode(200)
                .body(containsString("hat geändert:"))
                .body(containsString("Titel"))
                .body(containsString("hat verschoben:"))
                .body(containsString("Hilfe!"))
                .body(containsString("auf „irgendwann“ verschoben"));
    }

    static String today() {
        return LocalDate.now(ZONE).toString();
    }

    static long task(String creator, String assignee, int pointsValue) {
        String title = "Regel " + UUID.randomUUID();
        as(creator).formParam("title", title).formParam("assigneeId", userId(assignee)).formParam("points", pointsValue)
                .formParam("date", today()).post("/tasks").then().statusCode(303);
        return find(title).id;
    }

    static Task find(String title) {
        return QuarkusTransaction.requiringNew().call(() -> Task.<Task>find("title", title).firstResult());
    }

    static long instance(long templateId, LocalDate date) {
        return QuarkusTransaction.requiringNew().call(() -> Task.<Task>find("template.id = ?1 and date = ?2", templateId, date).firstResult().id);
    }

    static List<TaskEvent> events(long taskId) {
        return QuarkusTransaction.requiringNew().call(() -> {
            List<TaskEvent> events = TaskEvent.list("task.id = ?1 order by createdAt desc, id desc", taskId);
            events.forEach(e -> {
                if (e.actor != null) {
                    e.actor.displayName.length();
                }
            });
            return events;
        });
    }

    int balance(String email) {
        return QuarkusTransaction.requiringNew().call(() -> points.available(AppUser.findByEmail(email).orElseThrow()));
    }
}
