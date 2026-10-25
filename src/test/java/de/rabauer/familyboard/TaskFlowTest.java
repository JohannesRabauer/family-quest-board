package de.rabauer.familyboard;

import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.KID2;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.as;
import static de.rabauer.familyboard.TestSupport.userId;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Reward;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.service.PointsService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

@QuarkusTest
class TaskFlowTest {

    @Inject
    PointsService points;

    @Test
    void kidFinishesTaskAndParentApprovesIt() {
        long kid = userId(KID);
        int before = balance(KID);
        String title = "Homework " + UUID.randomUUID();

        // Kids cannot give themselves points (or tasks to others): their own tasks start at 0 ...
        as(KID).formParam("title", title).formParam("assigneeId", userId(KID2)).formParam("date", "")
                .formParam("points", 999).post("/tasks").then().statusCode(303);
        Task task = findTask(title);
        assertEquals(0, task.points);
        assertEquals(kid, task.assignee.id, "kids only create tasks for themselves");
        // ... and cannot change them afterwards; a parent adds the points.
        as(KID).formParam("title", title).formParam("points", 50).post("/tasks/" + task.id).then().statusCode(422);
        as(PARENT).formParam("title", title).formParam("points", 5).formParam("assigneeId", kid).formParam("date", "")
                .post("/tasks/" + task.id).then().statusCode(303);
        assertEquals(5, findTask(title).points);
        assertEquals(null, task.date, "empty date means backlog");

        as(KID).formParam("date", java.time.LocalDate.now(java.time.ZoneId.of("Europe/Berlin")).toString())
                .post("/tasks/" + task.id + "/plan").then().statusCode(303);
        as(KID).header("Accept", "application/json").post("/tasks/" + task.id + "/advance").then()
                .statusCode(200).body("status", equalTo("DOING"));
        as(KID).header("Accept", "application/json").formParam("status", "DONE").formParam("order", task.id.toString())
                .post("/tasks/" + task.id + "/move").then()
                .statusCode(200).body("status", equalTo("DONE")).body("awaitingApproval", equalTo(true));

        // Dragging to Done does not pay out yet, and kids cannot approve their own work.
        assertEquals(before, balance(KID));
        as(KID).post("/tasks/" + task.id + "/approve").then().statusCode(403);
        as(PARENT).get("/approvals").then().statusCode(200).body(containsString(title));

        as(PARENT).post("/tasks/" + task.id + "/approve").then().statusCode(303);
        assertEquals(TaskStatus.APPROVED, findTask(title).status);
        assertEquals(before + 5, balance(KID));

        // Approved tasks are locked.
        as(KID).header("Accept", "application/json").formParam("status", "TODO").formParam("order", "")
                .post("/tasks/" + task.id + "/move").then().statusCode(422);
        assertEquals(kid, findTask(title).assignee.id);
    }

    @Test
    void parentCanSendWorkBack() {
        String title = "Clean room " + UUID.randomUUID();
        as(PARENT).formParam("title", title).formParam("assigneeId", userId(KID)).formParam("points", 12)
                .formParam("date", java.time.LocalDate.now(java.time.ZoneId.of("Europe/Berlin")).toString())
                .post("/tasks").then().statusCode(303);
        Task task = findTask(title);
        assertEquals(12, task.points);
        as(KID).header("Accept", "application/json").formParam("status", "DONE").formParam("order", "")
                .post("/tasks/" + task.id + "/move").then().statusCode(200);
        as(PARENT).post("/tasks/" + task.id + "/reject").then().statusCode(303);
        assertEquals(TaskStatus.DOING, findTask(title).status);
    }

    @Test
    void taskWithLengthCountsDownFromStartToFinish() {
        String title = "Guitar " + UUID.randomUUID();
        as(PARENT).formParam("title", title).formParam("assigneeId", userId(KID)).formParam("duration", 15)
                .formParam("date", java.time.LocalDate.now(java.time.ZoneId.of("Europe/Berlin")).toString())
                .post("/tasks").then().statusCode(303);
        Task task = findTask(title);
        assertEquals(Integer.valueOf(15), task.durationMinutes);
        as(KID).get("/tasks/" + task.id).then().statusCode(200)
                .body(containsString("data-task-step")).body(containsString("15:00"));

        // "Start now" moves the task to Doing but leaves the timer alone; a second tap does not skip to Done.
        as(KID).header("Accept", "application/json").formParam("to", "DOING").post("/tasks/" + task.id + "/step").then()
                .statusCode(200).body("status", equalTo("DOING")).body("remainingSeconds", equalTo(900)).body("timerRunning", equalTo(false));
        as(KID).header("Accept", "application/json").formParam("to", "DOING").post("/tasks/" + task.id + "/step").then()
                .statusCode(200).body("status", equalTo("DOING"));
        assertNull(findTask(title).startedAt);

        // The timer has its own start, pause and reset.
        as(KID).header("Accept", "application/json").post("/tasks/" + task.id + "/timer/start").then()
                .statusCode(200).body("timerRunning", equalTo(true));
        assertNotNull(findTask(title).startedAt);
        as(KID).get("/tasks/" + task.id).then().statusCode(200).body(containsString("data-running"))
                .body(containsString("timer/pause"));
        QuarkusTransaction.requiringNew().run(() -> Task.<Task>findById(task.id).startedAt = Task.<Task>findById(task.id).startedAt.minusSeconds(120));
        as(KID).header("Accept", "application/json").post("/tasks/" + task.id + "/timer/pause").then()
                .statusCode(200).body("timerRunning", equalTo(false)).body("remainingSeconds", org.hamcrest.Matchers.lessThanOrEqualTo(780));
        Task paused = findTask(title);
        assertNull(paused.startedAt);
        assertTrue(paused.timerElapsedSeconds >= 120);
        as(KID).get("/tasks/" + task.id).then().statusCode(200).body(containsString("Weiter")).body(containsString("Pausiert"));
        as(KID2).header("Accept", "application/json").post("/tasks/" + task.id + "/timer/start").then().statusCode(422);

        // Reset: full time again and stopped, not running.
        as(KID).header("Accept", "application/json").post("/tasks/" + task.id + "/timer/reset").then()
                .statusCode(200).body("remainingSeconds", equalTo(900)).body("timerRunning", equalTo(false));
        assertNull(findTask(title).startedAt);
        assertEquals(0, findTask(title).timerElapsedSeconds);

        // Finishing the task does not depend on the timer. Without JavaScript the form post redirects back.
        as(KID).header("Accept", "application/json").post("/tasks/" + task.id + "/timer/start").then().statusCode(200);
        as(KID).formParam("to", "DONE").post("/tasks/" + task.id + "/step").then()
                .statusCode(303);
        assertEquals(TaskStatus.DONE, findTask(title).status);
        assertNotNull(findTask(title).startedAt, "the timer keeps running");
        // "Not finished after all": one step back, but never two at once.
        as(KID).header("Accept", "application/json").formParam("to", "TODO").post("/tasks/" + task.id + "/step").then()
                .statusCode(422);
        as(KID).header("Accept", "application/json").formParam("to", "DOING").post("/tasks/" + task.id + "/step").then()
                .statusCode(200).body("status", equalTo("DOING"));
        as(KID).header("Accept", "application/json").post("/tasks/" + task.id + "/timer/nonsense").then().statusCode(422);
    }

    @Test
    void kidsCannotMoveSomeoneElsesTasks() {
        String title = "Not yours " + UUID.randomUUID();
        as(PARENT).formParam("title", title).formParam("assigneeId", userId(KID2))
                .formParam("date", java.time.LocalDate.now(java.time.ZoneId.of("Europe/Berlin")).toString())
                .post("/tasks").then().statusCode(303);
        Task task = findTask(title);
        as(KID).header("Accept", "application/json").post("/tasks/" + task.id + "/advance").then().statusCode(422);
        // ... but they can look at the other board.
        as(KID).get("/board?user=" + userId(KID2)).then().statusCode(200).body(containsString(title));
    }

    @Test
    void commentsAreAddedWithHtmx() {
        String title = "Comment me " + UUID.randomUUID();
        as(KID).formParam("title", title).formParam("assigneeId", userId(KID)).post("/tasks").then().statusCode(303);
        Task task = findTask(title);
        as(PARENT).header("HX-Request", "true").formParam("text", "Great job!")
                .post("/tasks/" + task.id + "/comments").then().statusCode(200).body(containsString("Great job!"));
        as(PARENT).header("HX-Request", "true").formParam("text", "  ")
                .post("/tasks/" + task.id + "/comments").then().statusCode(422);
        as(KID).get("/tasks/" + task.id).then().statusCode(200).body(containsString("Great job!"));
    }

    @Test
    void redeemingNeedsEnoughPointsAndParentConfirmation() {
        long kid2 = userId(KID2);
        long rewardId = QuarkusTransaction.requiringNew().call(() -> {
            Reward reward = new Reward();
            reward.title = "Ice cream";
            reward.cost = 30;
            reward.persist();
            return reward.id;
        });
        int before = balance(KID2);
        as(KID2).post("/shop/" + rewardId + "/redeem").then().statusCode(before >= 30 ? 303 : 422);

        as(PARENT).formParam("userId", kid2).formParam("delta", 40).formParam("note", "Birthday")
                .post("/points/adjust").then().statusCode(303);
        int funded = balance(KID2);
        assertEquals(before + 40, funded);

        as(KID2).post("/shop/" + rewardId + "/redeem").then().statusCode(303);
        // The cost is reserved right away so it cannot be spent twice.
        assertEquals(funded - 30, balance(KID2));
        as(KID2).get("/shop").then().statusCode(200).body(containsString("Ice cream"));

        long entryId = QuarkusTransaction.requiringNew().call(() ->
                de.rabauer.familyboard.model.PointEntry.listPendingRedemptions().stream()
                        .filter(e -> e.user.id.equals(kid2)).findFirst().orElseThrow().id);
        as(PARENT).post("/approvals/redemptions/" + entryId + "/decline").then().statusCode(303);
        assertEquals(funded, balance(KID2), "declined redemptions are refunded");
    }

    @Test
    void pickingAChorePutsItOnTodaysBoard() {
        de.rabauer.familyboard.model.Chore chore = QuarkusTransaction.requiringNew().call(() ->
                de.rabauer.familyboard.model.Chore.listActive().get(0));
        String kid = TestSupport.newKid("Picker");
        as(kid).post("/chores/" + chore.id + "/pick").then().statusCode(303);
        as(kid).get("/board").then().statusCode(200).body(containsString(chore.title));
    }

    private static Task findTask(String title) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Task task = Task.find("title", title).firstResult();
            assertNotNull(task, "task " + title);
            task.assignee.id.longValue();
            return task;
        });
    }

    private int balance(String email) {
        return QuarkusTransaction.requiringNew().call(() -> points.available(AppUser.findByEmail(email).orElseThrow()));
    }
}
