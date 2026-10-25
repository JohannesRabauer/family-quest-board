package de.rabauer.familyboard.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.KID2;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.service.PointsService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/** Creating, planning, editing, doing, approving and deleting tasks through the UI. */
@QuarkusTest
class TaskE2eTest extends BrowserTest {

    @Inject
    PointsService points;

    @Test
    void parentCreatesATaskWithOwnSymbolAndLengthAndKidDoesItOnTheTaskPage() {
        String title = "Gitarre üben " + UUID.randomUUID();
        Page parent = open(PARENT);
        parent.navigate("/tasks/new");
        parent.locator("input[name=title]").fill(title);
        parent.locator("[data-custom-emoji]").fill("🦄");
        parent.locator("select[name=assigneeId]").selectOption(new SelectOption().setLabel("Kid"));
        parent.locator("input[name=date]").fill(today().toString());
        parent.locator(".duration-pick label", new Page.LocatorOptions().setHasText("15 Min.")).click();
        parent.locator("input[name=points]").fill("7");
        parent.locator("textarea[name=description]").fill("Mit Metronom");
        parent.locator("form.form button.primary").click();

        Task created = task(title);
        assertEquals("🦄", created.emoji);
        assertEquals(Integer.valueOf(15), created.durationMinutes);
        assertEquals(7, created.points);
        assertEquals(today(), created.date);

        Page kid = open(KID);
        kid.navigate("/board");
        assertThat(card(kid, title).locator(".emoji")).hasText("🦄");
        assertThat(card(kid, title).locator(".duration-chip")).containsText("15");
        assertThat(column(kid, "TODO").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);

        // The task page shows the full time on an idle ring and a start button.
        card(kid, title).locator("a.title").click();
        assertThat(kid.locator(".task-detail h1")).containsText(title);
        assertThat(kid.locator(".description")).hasText("Mit Metronom");
        assertThat(kid.locator("[data-points-badge]")).hasText("⭐ 7 Punkte");
        assertThat(kid.locator(".timer.idle [data-timer-text]")).hasText("15:00");

        // Starting the task does not start the timer.
        kid.locator("[data-task-step] button", new Page.LocatorOptions().setHasText("Jetzt starten")).click(FORCE);
        assertThat(kid.locator(".rocket")).hasCount(1);
        assertThat(kid.locator(".chip.status-DOING")).isVisible();
        assertEquals(TaskStatus.DOING, task(title).status);
        assertThat(kid.locator(".timer.idle [data-timer-text]")).hasText("15:00");
        assertNull(task(title).startedAt);

        // The timer's own start button; the ring is a coloured stroke, not a filled disc, and counts down.
        kid.locator(".timer-controls button", new Page.LocatorOptions().setHasText("Start")).click();
        assertThat(kid.locator(".timer[data-running]")).isVisible();
        assertThat(kid.locator(".timer-face small")).hasText("noch");
        assertEquals("none", kid.evaluate("getComputedStyle(document.querySelector('.timer .bar')).fill"));
        assertNotEquals("rgb(0, 0, 0)", kid.evaluate("getComputedStyle(document.querySelector('.timer .bar')).stroke"));
        String first = kid.locator("[data-timer-text]").textContent();
        assertTrue(first.matches("1[45]:\\d\\d"), first);
        kid.waitForTimeout(1300);
        assertNotEquals(first, kid.locator("[data-timer-text]").textContent());

        // Pause keeps the time; it does not run on while paused.
        kid.locator(".timer-controls button", new Page.LocatorOptions().setHasText("Pause")).click();
        assertThat(kid.locator(".timer.paused")).isVisible();
        assertThat(kid.locator(".timer-face small")).containsText("Pausiert");
        String pausedAt = kid.locator("[data-timer-text]").textContent();
        kid.waitForTimeout(1300);
        assertEquals(pausedAt, kid.locator("[data-timer-text]").textContent());
        assertTrue(task(title).isTimerPaused());
        kid.locator(".timer-controls button", new Page.LocatorOptions().setHasText("Weiter")).click();
        assertThat(kid.locator(".timer[data-running]")).isVisible();

        // Reset asks first; "Cancel" keeps the timer, "OK" stops it at the full time.
        var startedAt = task(title).startedAt;
        dismissNextDialog(kid);
        kid.locator("form[action$='/timer/reset'] button").click();
        kid.waitForTimeout(500);
        assertEquals(startedAt, task(title).startedAt);
        kid.locator("form[action$='/timer/reset'] button").click();
        assertThat(kid.locator(".timer.idle [data-timer-text]")).hasText("15:00");
        assertThat(kid.locator(".timer[data-running]")).hasCount(0);
        assertNull(task(title).startedAt);
        assertEquals(0, task(title).timerElapsedSeconds);

        // Finishing does not need the timer.
        kid.locator("[data-task-step] button", new Page.LocatorOptions().setHasText("Fertig")).click();
        assertThat(kid.locator(".confetti")).hasCount(1);
        assertThat(kid.locator(".float-text")).containsText("+7");
        assertThat(kid.locator(".chip.status-DONE")).isVisible(new com.microsoft.playwright.assertions.LocatorAssertions.IsVisibleOptions().setTimeout(8000));
        assertThat(kid.locator(".chip.wait")).isVisible();
        assertEquals(TaskStatus.DONE, task(title).status);

        // The parent approves it and the kid's balance grows.
        int before = balance(KID);
        parent.navigate("/approvals");
        parent.locator(".approval-list li", new Page.LocatorOptions().setHasText(title)).locator("button.ok").click();
        assertThat(parent.locator(".approval-list li", new Page.LocatorOptions().setHasText(title))).hasCount(0);
        assertEquals(TaskStatus.APPROVED, task(title).status);
        assertEquals(before + 7, balance(KID));
        kid.navigate("/board");
        assertThat(kid.locator(".pill.points b")).hasText(String.valueOf(before + 7), new com.microsoft.playwright.assertions.LocatorAssertions.HasTextOptions().setTimeout(5000));
        assertThat(card(kid, title).locator(".chip.ok")).isVisible();
        kid.navigate("/tasks/" + created.id);
        assertThat(kid.locator("[data-points-badge]")).containsText("7 Punkte");
        assertThat(kid.locator("[data-points-badge] .earned")).hasText("✅ verdient");
    }

    @Test
    void parentSendsWorkBackAndThePausedTimerStaysAsItWas() {
        String title = "Zimmer " + UUID.randomUUID();
        Page kid = open(KID);
        createFor(kid, title, null, "10 Min.");
        Task task = task(title);
        kid.navigate("/tasks/" + task.id);
        kid.locator(".timer-controls button", new Page.LocatorOptions().setHasText("Start")).click();
        assertThat(kid.locator(".timer[data-running]")).isVisible();
        kid.locator(".timer-controls button", new Page.LocatorOptions().setHasText("Pause")).click();
        assertThat(kid.locator(".timer.paused")).isVisible();
        String left = kid.locator("[data-timer-text]").textContent();
        kid.locator("[data-task-step] button", new Page.LocatorOptions().setHasText("Jetzt starten")).click(FORCE);
        assertThat(kid.locator(".chip.status-DOING")).isVisible();
        kid.locator("[data-task-step] button", new Page.LocatorOptions().setHasText("Fertig")).click();
        assertThat(kid.locator(".chip.status-DONE")).isVisible(new com.microsoft.playwright.assertions.LocatorAssertions.IsVisibleOptions().setTimeout(8000));

        Page parent = open(PARENT);
        parent.navigate("/approvals");
        parent.locator(".approval-list li", new Page.LocatorOptions().setHasText(title)).locator("button.ghost").click();
        assertEquals(TaskStatus.DOING, task(title).status);

        kid.reload();
        assertThat(kid.locator(".timer.paused [data-timer-text]")).hasText(left);
    }

    @Test
    void kidCreatesABacklogTaskAndPlansItForToday() {
        String title = "Irgendwann " + UUID.randomUUID();
        Page kid = open(KID);
        kid.navigate("/tasks/new?backlog=true");
        kid.locator("input[name=title]").fill(title);
        assertThat(kid.locator("input[name=points]")).hasCount(0);
        kid.locator("form.form button.primary").click();
        assertNull(task(title).date);
        assertEquals(0, task(title).points, "kids' own tasks start without points");

        kid.navigate("/board");
        assertThat(kid.locator("#backlog")).containsText(title);
        kid.locator("#backlog li", new Page.LocatorOptions().setHasText(title)).locator("button").click();
        assertEquals(today(), task(title).date);
        assertThat(card(kid, title)).isVisible();

        // ... and back into the backlog from the task page.
        kid.navigate("/tasks/" + task(title).id);
        kid.locator("form[action$='/plan'] button", new Page.LocatorOptions().setHasText("irgendwann")).click();
        assertNull(task(title).date);
    }

    @Test
    void editingKeepsOwnSymbolAndChangesLengthThenDeleteAsksFirst() {
        String title = "Bearbeiten " + UUID.randomUUID();
        Page parent = open(PARENT);
        createFor(parent, title, "🐉", null);
        Task task = task(title);
        assertNull(task.durationMinutes);

        parent.navigate("/tasks/" + task.id + "/edit");
        assertThat(parent.locator(".emoji-pick:not(.duration-pick) [data-custom-radio]")).isChecked();
        assertThat(parent.locator("[data-custom-emoji]")).hasValue("🐉");
        assertThat(parent.locator(".duration-pick input[name=duration]").first()).isChecked();
        parent.locator("[data-custom-duration]").fill("45");
        parent.locator("input[name=title]").fill(title + " neu");
        parent.locator("form.form button.primary").click();
        assertThat(parent.locator(".task-detail h1")).containsText(title + " neu");
        assertThat(parent.locator(".facts")).containsText("45 Min.");
        assertEquals(Integer.valueOf(45), task(title + " neu").durationMinutes);

        parent.navigate("/tasks/" + task.id + "/edit");
        parent.locator(".duration-pick label", new Page.LocatorOptions().setHasText("ohne")).click();
        parent.locator("form.form button.primary").click();
        assertNull(task(title + " neu").durationMinutes);

        dismissNextDialog(parent);
        parent.locator("form[action$='/delete'] button").click();
        assertEquals(1L, count(title + " neu"));
        parent.locator("form[action$='/delete'] button").click();
        parent.waitForURL("**/board**");
        assertEquals(0L, count(title + " neu"));
    }

    @Test
    void commentsAppearWithoutReloading() {
        String title = "Kommentar " + UUID.randomUUID();
        Page kid = open(KID);
        createFor(kid, title, null, null);
        kid.navigate("/tasks/" + task(title).id);
        assertThat(kid.locator("#no-comments")).isVisible();
        kid.locator(".comment-form textarea").fill("Bin gleich fertig!");
        kid.locator(".comment-form button").click();
        assertThat(kid.locator("#comment-list .comment")).containsText("Bin gleich fertig!");
        assertThat(kid.locator("#no-comments")).hasCount(0);
        assertThat(kid.locator(".comment-form textarea")).hasValue("");

        Page parent = open(PARENT);
        parent.navigate("/tasks/" + task(title).id);
        assertThat(parent.locator("#comment-list")).containsText("Bin gleich fertig!");
        parent.navigate("/board?user=" + task(title).assignee.id);
        assertThat(card(parent, title)).containsText("💬 1");
    }

    @Test
    void parentCreatesARecurringTaskWithLengthAndStopsIt() {
        String title = "Jeden Tag " + UUID.randomUUID();
        Page parent = open(PARENT);
        parent.navigate("/tasks/new");
        parent.locator("input[name=title]").fill(title);
        parent.locator("select[name=assigneeId]").selectOption(new SelectOption().setLabel("Kid2"));
        parent.locator("input[name=date]").fill(today().toString());
        parent.locator(".duration-pick label", new Page.LocatorOptions().setHasText("30 Min.")).click();
        parent.locator("details.repeat summary").click();
        parent.locator("select[name=repeat]").selectOption("DAILY");
        assertThat(parent.locator("[data-show-for=WEEKDAYS]")).isHidden();
        parent.locator("select[name=repeat]").selectOption("WEEKDAYS");
        assertThat(parent.locator("[data-show-for=WEEKDAYS]")).isVisible();
        parent.locator("select[name=repeat]").selectOption("DAILY");
        parent.locator("form.form button.primary").click();

        Page kid2 = open(KID2);
        kid2.navigate("/board");
        assertThat(card(kid2, title)).isVisible();
        assertThat(card(kid2, title)).containsText("🔁");
        assertThat(card(kid2, title).locator(".duration-chip")).containsText("30");
        kid2.navigate("/board?date=" + today().plusDays(1));
        assertThat(card(kid2, title)).isVisible();

        parent.navigate("/admin");
        parent.locator("li, tr", new Page.LocatorOptions().setHasText(title)).locator("form[action*='/recurring/'] button").click();
        kid2.navigate("/board?date=" + today().plusDays(2));
        assertThat(card(kid2, title)).hasCount(0);
    }

    @Test
    void kidsSeeOtherBoardsButCannotChangeThem() {
        String title = "Nicht deins " + UUID.randomUUID();
        Page parent = open(PARENT);
        createFor(parent, title, null, null, "Kid2");
        Page kid = open(KID);
        kid.navigate("/board?user=" + task(title).assignee.id);
        assertThat(kid.locator(".note")).isVisible();
        assertThat(card(kid, title)).hasClass(java.util.regex.Pattern.compile("locked"));
        assertThat(card(kid, title).locator(".advance")).hasCount(0);
        kid.navigate("/tasks/" + task(title).id);
        assertThat(kid.locator("[data-task-step]")).hasCount(0);
        assertThat(kid.locator("a[href$='/edit']")).hasCount(0);
    }

    // ---------- helpers ----------

    static void createFor(Page page, String title, String emoji, String duration) {
        createFor(page, title, emoji, duration, null);
    }

    static void createFor(Page page, String title, String emoji, String duration, String assignee) {
        page.navigate("/tasks/new");
        page.locator("input[name=title]").fill(title);
        if (emoji != null) {
            page.locator("[data-custom-emoji]").fill(emoji);
        }
        if (assignee != null) {
            page.locator("select[name=assigneeId]").selectOption(new SelectOption().setLabel(assignee));
        }
        page.locator("input[name=date]").fill(today().toString());
        if (duration != null) {
            page.locator(".duration-pick label", new Page.LocatorOptions().setHasText(duration)).click();
        }
        page.locator("form.form button.primary").click();
        page.waitForURL("**/board**");
    }

    int balance(String email) {
        return QuarkusTransaction.requiringNew().call(() -> points.available(AppUser.findByEmail(email).orElseThrow()));
    }

    static long count(String title) {
        return QuarkusTransaction.requiringNew().call(() -> Task.count("title", title));
    }
}
