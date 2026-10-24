package de.rabauer.familyboard.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.KID2;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.as;
import static de.rabauer.familyboard.TestSupport.userId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

import de.rabauer.familyboard.model.TaskStatus;
import io.quarkus.test.junit.QuarkusTest;

/** Moving tasks forward and back with buttons (no dragging needed), and the parents' shortcuts. */
@QuarkusTest
class BoardButtonsE2eTest extends BrowserTest {

    @Test
    void cardButtonsMoveATaskForwardAndBack() {
        String title = "Hin und her " + UUID.randomUUID();
        Page kid = boardWith(title);
        Locator card = card(kid, title);

        // To do: only "go".
        assertThat(card.locator(".step.go")).hasText("🚀 Los geht’s");
        assertThat(card.locator(".step.back")).hasCount(0);

        card.locator(".step.go").click(FORCE);
        assertThat(column(kid, "DOING").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
        assertThat(card.locator(".step.finish")).hasText("🎉 Fertig");
        assertThat(card.locator(".step.back")).hasAttribute("aria-label", "Zurück zu „Zu tun“");

        // Back to To do.
        card.locator(".step.back").click();
        assertThat(column(kid, "TODO").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
        assertEquals(TaskStatus.TODO, task(title).status);
        assertThat(card.locator(".step.go")).isVisible();

        // Forward twice, then back from Done ("not finished after all").
        card.locator(".step.go").click(FORCE);
        assertThat(card.locator(".step.finish")).isVisible();
        card.locator(".step.finish").click();
        assertThat(column(kid, "DONE").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
        assertThat(card.locator(".step.advance")).hasCount(0);
        assertThat(card.locator(".step.back")).hasAttribute("aria-label", "Zurück zu „Mache ich“");
        card.locator(".step.back").click();
        assertThat(column(kid, "DOING").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
        assertEquals(TaskStatus.DOING, task(title).status);
        assertEquals(null, task(title).completedAt);

        // Still right after a reload.
        kid.reload();
        assertThat(column(kid, "DOING").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
    }

    @Test
    void cardButtonsAreBigEnoughForSmallFingers() {
        String title = "Große Knöpfe " + UUID.randomUUID();
        Page kid = boardWith(title);
        kid.setViewportSize(375, 812);
        card(kid, title).locator(".step.go").click(FORCE);
        assertThat(card(kid, title).locator(".step.finish")).isVisible();
        card(kid, title).evaluate("el => Promise.all(el.getAnimations({ subtree: true }).map(a => a.finished))");
        List<Locator> steps = card(kid, title).locator(".step").all();
        assertEquals(2, steps.size());
        for (Locator step : steps) {
            assertTrue(step.boundingBox().height >= 44, "button height " + step.boundingBox().height);
        }
        double gap = steps.get(1).boundingBox().x - (steps.get(0).boundingBox().x + steps.get(0).boundingBox().width);
        assertTrue(gap >= 8, "gap between buttons " + gap);
    }

    @Test
    void cardsCanBeDraggedByTheirTitle() {
        String email = "titel-" + UUID.randomUUID() + "@example.com";
        as(PARENT).formParam("email", email).formParam("displayName", "Titel").formParam("role", "CHILD")
                .formParam("color", "#4dabf7").post("/admin/users").then().statusCode(303);
        String title = "Am Titel ziehen " + UUID.randomUUID();
        as(email).formParam("title", title).formParam("date", today().toString()).post("/tasks").then().statusCode(303);

        Page kid = open(email);
        kid.navigate("/board");
        var from = card(kid, title).locator("a.title").boundingBox();
        var to = column(kid, "DOING").boundingBox();
        kid.mouse().move(from.x + from.width / 2, from.y + from.height / 2);
        kid.mouse().down();
        for (int i = 1; i <= 20; i++) {
            kid.mouse().move(from.x + from.width / 2 + (to.x + to.width / 2 - from.x - from.width / 2) * i / 20,
                    from.y + from.height / 2 + (to.y + 40 - from.y - from.height / 2) * i / 20);
            kid.waitForTimeout(15);
        }
        kid.mouse().up();
        assertThat(column(kid, "DOING").locator(".card[data-title=\"" + title + "\"]")).hasCount(1);
        kid.waitForCondition(() -> task(title).status == TaskStatus.DOING);
        assertTrue(kid.url().endsWith("/board"), "dragging did not open the task: " + kid.url());
    }

    @Test
    void taskPageHasAWayBack() {
        String title = "Zurück auf der Seite " + UUID.randomUUID();
        boardWith(title);
        Page kid = open(KID);
        kid.navigate("/tasks/" + task(title).id);
        assertThat(kid.locator("form[data-back]")).hasCount(0);
        kid.locator("[data-task-step] button", new Page.LocatorOptions().setHasText("Jetzt starten")).click(FORCE);
        assertThat(kid.locator(".rocket")).hasCount(1);
        assertThat(kid.locator(".chip.status-DOING")).isVisible();

        kid.locator("form[data-back] button").click();
        assertThat(kid.locator(".chip.status-TODO")).isVisible();
        assertEquals(TaskStatus.TODO, task(title).status);

        kid.locator("[data-task-step] button", new Page.LocatorOptions().setHasText("Jetzt starten")).click(FORCE);
        assertThat(kid.locator(".chip.status-DOING")).isVisible();
        kid.locator("[data-task-step] button", new Page.LocatorOptions().setHasText("Fertig")).click();
        assertThat(kid.locator(".chip.status-DONE")).isVisible(new com.microsoft.playwright.assertions.LocatorAssertions.IsVisibleOptions().setTimeout(8000));
        assertThat(kid.locator("form[data-back] button")).containsText("Doch noch nicht fertig");
        kid.locator("form[data-back] button").click();
        assertThat(kid.locator(".chip.status-DOING")).isVisible();
        assertEquals(TaskStatus.DOING, task(title).status);
    }

    @Test
    void kidsGetNoButtonsOnOtherBoardsOrApprovedTasks() {
        String title = "Fremd " + UUID.randomUUID();
        as(PARENT).formParam("title", title).formParam("assigneeId", userId(KID2)).formParam("date", today().toString())
                .post("/tasks").then().statusCode(303);
        Page kid = open(KID);
        kid.navigate("/board?user=" + userId(KID2));
        assertThat(card(kid, title).locator(".step")).hasCount(0);
        as(KID).header("Accept", "application/json").post("/tasks/" + task(title).id + "/back").then().statusCode(422);
    }

    @Test
    void parentsSwitchBetweenBoardsAndAddTasksFromTheFamilyPage() {
        Page parent = open(PARENT);
        parent.navigate("/board");
        Locator chips = parent.locator(".member-switch .member-chip");
        assertTrue(chips.count() >= 3, "a chip per family member");
        assertThat(parent.locator(".member-switch .member-chip.active")).containsText("Parent");
        parent.locator(".member-switch .member-chip", new Page.LocatorOptions().setHasText("Kid2")).click();
        assertThat(parent.locator(".greeting h1")).containsText("Kid2");
        assertThat(parent.locator(".member-switch .member-chip.active")).containsText("Kid2");

        Page kid = open(KID);
        kid.navigate("/board");
        assertThat(kid.locator(".member-switch")).hasCount(0);

        // Family page: "task for ..." opens the form with that member selected.
        String done = "Zum Freigeben " + UUID.randomUUID();
        as(KID2).formParam("title", done).formParam("date", today().toString()).post("/tasks").then().statusCode(303);
        as(KID2).header("Accept", "application/json").formParam("status", "DONE").formParam("order", "")
                .post("/tasks/" + task(done).id + "/move").then().statusCode(200);
        parent.navigate("/family");
        Locator kid2 = parent.locator(".member-wrap", new Page.LocatorOptions().setHas(parent.locator("h2", new Page.LocatorOptions().setHasText(java.util.regex.Pattern.compile("^Kid2$")))));
        assertThat(kid2.locator(".member-actions .chip.wait")).containsText("zum Freigeben");
        kid2.locator(".member-actions a.btn").click();
        assertThat(parent.locator("select[name=assigneeId] option[selected]")).hasText("Kid2");
        kid.navigate("/family");
        assertThat(kid.locator(".member-actions")).hasCount(0);
    }

    @Test
    void mainButtonsHaveReadableContrast() {
        String title = "Kontrast " + UUID.randomUUID();
        Page kid = boardWith(title);
        card(kid, title).locator(".step.go").click(FORCE);
        assertThat(card(kid, title).locator(".step.finish")).isVisible();
        for (String selector : List.of(".step.finish", ".fab")) {
            double ratio = contrast(kid, selector);
            assertTrue(ratio >= 4.5, selector + " contrast " + ratio);
        }
        Page parent = open(PARENT);
        parent.navigate("/approvals");
        parent.navigate("/tasks/new");
        assertTrue(contrast(parent, "form.form button.primary") >= 4.5);
    }

    /** White text against the button's (darkest gradient) background colour. */
    private static double contrast(Page page, String selector) {
        return ((Number) page.evaluate("sel => {" +
                "const el = document.querySelector(sel); const cs = getComputedStyle(el);" +
                "const colors = (cs.backgroundImage + ' ' + cs.backgroundColor).match(/rgba?\\([^)]*\\)/g)" +
                "  .map(c => c.match(/\\d+(\\.\\d+)?/g).map(Number)).filter(c => c.length < 4 || c[3] > 0);" +
                "const lum = ([r, g, b]) => [r, g, b].map(v => v / 255).map(v => v <= .03928 ? v / 12.92 : ((v + .055) / 1.055) ** 2.4)" +
                "  .reduce((s, v, i) => s + v * [.2126, .7152, .0722][i], 0);" +
                "const text = lum(cs.color.match(/\\d+/g).map(Number));" +
                "return Math.min(...colors.map(c => { const l = lum(c); const [a, b] = l > text ? [l, text] : [text, l]; return (a + .05) / (b + .05); }));" +
                "}", selector)).doubleValue();
    }

    private Page boardWith(String title) {
        as(KID).formParam("title", title).formParam("date", today().toString()).post("/tasks").then().statusCode(303);
        Page kid = open(KID);
        kid.navigate("/board");
        assertThat(card(kid, title)).isVisible();
        return kid;
    }
}
