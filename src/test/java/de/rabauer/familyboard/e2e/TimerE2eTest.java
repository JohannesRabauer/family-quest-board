package de.rabauer.familyboard.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.as;
import static de.rabauer.familyboard.TestSupport.userId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.microsoft.playwright.Page;

import de.rabauer.familyboard.model.TaskStatus;
import io.quarkus.test.junit.QuarkusTest;

/** The countdown on the task page and on cards, the alarm when time is up, and moving cards on the board. */
@QuarkusTest
class TimerE2eTest extends BrowserTest {

    /** Counts the tones the page schedules, so the alarm can be checked without listening. */
    static final String AUDIO_SPY = """
            window.__tones = 0;
            const create = AudioContext.prototype.createOscillator;
            AudioContext.prototype.createOscillator = function () { window.__tones++; return create.call(this); };
            """;

    @Test
    void timeUpRingsTheAlarmUntilStopped() {
        String title = "Timer " + UUID.randomUUID();
        createForKid(title, 10);
        Page kid = open(KID);
        kid.addInitScript(AUDIO_SPY);
        kid.clock().install();
        kid.navigate("/tasks/" + task(title).id);

        kid.locator(".timer-controls button", new Page.LocatorOptions().setHasText("Start")).click();
        assertThat(kid.locator(".timer[data-running]")).isVisible();
        // A gentle 10-second chime is already queued on the audio clock, so it rings in a background tab too.
        int tones = ((Number) kid.evaluate("window.__tones")).intValue();
        assertTrue(tones >= 60, "alarm tones scheduled: " + tones);
        assertThat(kid.locator("[data-alarm-stop]")).isHidden();

        kid.clock().fastForward("09:00");
        assertThat(kid.locator(".timer")).hasClass(java.util.regex.Pattern.compile("hurry"));
        kid.clock().fastForward("01:05");
        assertThat(kid.locator("[data-timer-text]")).hasText("Zeit um!");
        assertThat(kid.locator(".timer")).hasClass(java.util.regex.Pattern.compile("\\bup\\b"));
        assertThat(kid.locator(".toast.due").last()).containsText("Zeit um");
        assertThat(kid.locator("[data-alarm-stop]")).isVisible();
        kid.locator("[data-alarm-stop]").click(FORCE);
        assertThat(kid.locator("[data-alarm-stop]")).isHidden();

        // Time running out does not finish the task.
        assertEquals(TaskStatus.TODO, task(title).status);

        // Reset (after confirming): the full time again, and stopped.
        kid.locator("form[action$='/timer/reset'] button").click();
        assertThat(kid.locator(".timer.idle [data-timer-text]")).hasText("10:00");
        assertThat(kid.locator(".timer")).not().hasClass(java.util.regex.Pattern.compile("\\bup\\b"));
        kid.clock().fastForward("00:05");
        assertThat(kid.locator("[data-timer-text]")).hasText("10:00");
    }

    @Test
    void runningTimerSurvivesAReload() {
        String title = "Reload " + UUID.randomUUID();
        createForKid(title, 30);
        Page kid = open(KID);
        kid.navigate("/tasks/" + task(title).id);
        kid.locator(".timer-controls button", new Page.LocatorOptions().setHasText("Start")).click();
        assertThat(kid.locator(".timer[data-running]")).isVisible();
        kid.waitForTimeout(1200);
        kid.reload();
        String text = kid.locator("[data-timer-text]").textContent();
        assertTrue(text.matches("29:5\\d"), text);
        assertThat(kid.locator(".timer-face small")).hasText("noch");
    }

    @Test
    void arrowButtonMovesACardThroughTheBoardWithoutTouchingTheTimer() {
        String title = "Pfeil " + UUID.randomUUID();
        createForKid(title, 15);
        Page kid = open(KID);
        kid.navigate("/board");
        assertThat(card(kid, title).locator(".duration-chip")).containsText("15");

        card(kid, title).locator(".advance").click(FORCE);
        assertThat(column(kid, "DOING").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
        assertThat(card(kid, title).locator(".timer-chip")).hasCount(0);
        assertThat(card(kid, title).locator(".duration-chip")).containsText("15");
        assertThat(card(kid, title)).hasClass(java.util.regex.Pattern.compile("wiggle"));
        assertEquals(TaskStatus.DOING, task(title).status);
        assertEquals(null, task(title).startedAt);

        card(kid, title).locator(".advance").click(FORCE);
        assertThat(column(kid, "DONE").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
        assertThat(card(kid, title).locator(".timer-chip")).hasCount(0);
        assertThat(card(kid, title).locator(".advance")).hasCount(0);
        assertThat(kid.locator(".float-text")).containsText("+5");
        assertEquals(TaskStatus.DONE, task(title).status);

        // Counts in the column headers follow along.
        int done = column(kid, "DONE").locator(".card").count();
        assertThat(kid.locator(".col-done .count")).hasText(String.valueOf(done));
    }

    @Test
    void cardTimerShowsTimeUpOnTheBoard() {
        String title = "Karte " + UUID.randomUUID();
        createForKid(title, 10);
        Page kid = open(KID);
        kid.clock().install();
        as(KID).header("Accept", "application/json").post("/tasks/" + task(title).id + "/timer/start").then().statusCode(200);
        kid.navigate("/board");
        assertThat(card(kid, title).locator(".timer-chip[data-running]")).isVisible();
        assertThat(column(kid, "TODO").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
        kid.clock().fastForward("10:05");
        assertThat(card(kid, title).locator(".timer-chip")).containsText("Zeit um!");
        assertThat(card(kid, title).locator(".timer-chip")).hasClass(java.util.regex.Pattern.compile("\\bup\\b"));
        assertThat(kid.locator(".toast.due", new Page.LocatorOptions().setHasText(title))).isVisible();
    }

    @Test
    void dragAndDropMovesACard() {
        // A new family member, so the board holds just this one card.
        String email = "drag-" + UUID.randomUUID() + "@example.com";
        as(de.rabauer.familyboard.TestSupport.PARENT).formParam("email", email).formParam("displayName", "Drag")
                .formParam("role", "CHILD").formParam("color", "#ff6b6b").post("/admin/users").then().statusCode(303);
        String title = "Ziehen " + UUID.randomUUID();
        as(email).formParam("title", title).formParam("duration", 10).formParam("date", today().toString())
                .post("/tasks").then().statusCode(303);

        Page kid = open(email);
        kid.navigate("/board");
        drag(kid, card(kid, title), column(kid, "DOING"));
        assertThat(column(kid, "DOING").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
        kid.waitForCondition(() -> task(title).status == TaskStatus.DOING);
        assertThat(card(kid, title).locator(".timer-chip")).hasCount(0);

        drag(kid, card(kid, title), column(kid, "TODO"));
        kid.waitForCondition(() -> task(title).status == TaskStatus.TODO);
        assertThat(card(kid, title).locator(".timer-chip")).hasCount(0);
        assertEquals(null, task(title).startedAt);
    }

    @Test
    void pausedTimerShowsOnTheCard() {
        String title = "Pausiert " + UUID.randomUUID();
        createForKid(title, 20);
        long id = task(title).id;
        as(KID).header("Accept", "application/json").post("/tasks/" + id + "/timer/start").then().statusCode(200);
        as(KID).header("Accept", "application/json").post("/tasks/" + id + "/timer/pause").then().statusCode(200);
        Page kid = open(KID);
        kid.navigate("/board");
        assertThat(card(kid, title).locator(".timer-chip.paused")).containsText(java.util.regex.Pattern.compile("⏸ (20:00|19:5\\d)"));
        String shown = card(kid, title).locator(".timer-chip").textContent();
        kid.waitForTimeout(1300);
        assertEquals(shown, card(kid, title).locator(".timer-chip").textContent());
    }

    @Test
    void dayNavigationAndFamilyPage() {
        Page kid = open(KID);
        kid.navigate("/board");
        kid.locator(".day-nav a").last().click();
        assertTrue(kid.url().contains("date=" + today().plusDays(1)), kid.url());
        assertThat(kid.locator(".greeting")).containsText("zu heute");
        kid.locator(".day-nav a").first().click();
        kid.locator(".day-nav a").first().click();
        assertTrue(kid.url().contains("date=" + today().minusDays(1)), kid.url());
        kid.locator(".day-nav input[type=date]").fill("2031-05-17");
        kid.waitForURL("**date=2031-05-17**");
        assertThat(kid.locator(".greeting")).containsText("17. Mai");

        kid.navigate("/family");
        assertThat(kid.locator("main")).containsText("Kid2");
        assertThat(kid.locator("main")).containsText("Parent");
    }

    static void createForKid(String title, int minutes) {
        as(de.rabauer.familyboard.TestSupport.PARENT).formParam("title", title).formParam("assigneeId", userId(KID))
                .formParam("duration", minutes).formParam("points", 5).formParam("date", today().toString())
                .post("/tasks").then().statusCode(303);
    }
}
