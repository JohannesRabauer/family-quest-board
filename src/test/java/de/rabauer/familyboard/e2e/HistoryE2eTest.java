package de.rabauer.familyboard.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.as;
import static de.rabauer.familyboard.TestSupport.userId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.SelectOption;

import de.rabauer.familyboard.model.TaskTemplate;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;

/** The history dialog, the series form for recurring tasks, and what kids see in the forms. */
@QuarkusTest
class HistoryE2eTest extends BrowserTest {

    @Test
    void historyOpensInADialogOverTheTask() {
        String title = "Mit Verlauf " + UUID.randomUUID();
        as(PARENT).formParam("title", title).formParam("assigneeId", userId(KID)).formParam("points", 3)
                .formParam("date", today().toString()).post("/tasks").then().statusCode(303);
        long id = task(title).id;
        as(KID).header("Accept", "application/json").post("/tasks/" + id + "/advance").then().statusCode(200);
        as(KID).formParam("text", "Fast fertig").post("/tasks/" + id + "/comments").then().statusCode(303);

        Page kid = open(KID);
        kid.navigate("/tasks/" + id);
        kid.locator("[data-history]").click();
        assertThat(kid.locator("dialog.sheet[open]")).isVisible();
        assertTrue(kid.url().endsWith("/tasks/" + id), "stays on the task page");
        assertThat(kid.locator("dialog .timeline li")).hasCount(3);
        assertThat(kid.locator("dialog .timeline li").nth(0)).containsText("Kid hat kommentiert");
        assertThat(kid.locator("dialog .timeline li").nth(0)).containsText("Fast fertig");
        assertThat(kid.locator("dialog .timeline li").nth(1)).containsText("hat verschoben: Zu tun → Mache ich");
        assertThat(kid.locator("dialog .timeline li").nth(2)).containsText("Parent hat die Aufgabe angelegt");
        kid.keyboard().press("Escape");
        assertThat(kid.locator("dialog.sheet")).hasCount(0);
        kid.locator("[data-history]").click();
        kid.locator(".sheet-close").click();
        assertThat(kid.locator("dialog.sheet")).hasCount(0);
    }

    @Test
    void parentEditsARecurringTaskFromTheTaskPage() {
        String title = "Serie " + UUID.randomUUID();
        Page parent = open(PARENT);
        parent.navigate("/tasks/new");
        parent.locator("input[name=title]").fill(title);
        parent.locator("select[name=assigneeId]").selectOption(new SelectOption().setLabel("Kid"));
        parent.locator("input[name=date]").fill(today().toString());
        parent.locator("details.repeat summary").click();
        parent.locator("select[name=repeat]").selectOption("DAILY");
        parent.locator("form.form button.primary").click();

        parent.navigate("/board?user=" + userId(KID));
        card(parent, title).locator("a.title").click();
        parent.locator("a", new Page.LocatorOptions().setHasText("Serie bearbeiten")).click();
        assertThat(parent.locator("h1")).containsText("Wiederkehrende Aufgabe bearbeiten");
        assertThat(parent.locator("details.repeat")).hasAttribute("open", "");
        assertThat(parent.locator("select[name=repeat]")).hasValue("DAILY");
        assertThat(parent.locator("input[name=date]")).hasCount(0);
        parent.locator("input[name=title]").fill(title + " neu");
        parent.locator(".duration-pick label", new Page.LocatorOptions().setHasText("15 Min.")).click();
        parent.locator("form.form button.primary").click();

        assertThat(parent.locator(".task-detail h1")).containsText(title + " neu");
        assertThat(parent.locator(".facts")).containsText("15 Min.");
        assertEquals(Integer.valueOf(15), QuarkusTransaction.requiringNew().call(
                () -> TaskTemplate.<TaskTemplate>find("title", title + " neu").firstResult().durationMinutes));

        parent.navigate("/admin#recurring");
        assertThat(parent.locator("#recurring li", new Page.LocatorOptions().setHasText(title + " neu")).locator("a", new com.microsoft.playwright.Locator.LocatorOptions().setHasText("Bearbeiten"))).isVisible();
    }

    @Test
    void kidsCreateTasksOnlyForThemselvesAndWithoutPoints() {
        Page kid = open(KID);
        kid.navigate("/tasks/new");
        assertThat(kid.locator("select[name=assigneeId]")).hasCount(0);
        assertThat(kid.locator("input[name=points]")).hasCount(0);
        assertThat(kid.locator("details.repeat")).hasCount(0);
        assertThat(kid.locator("form.form")).containsText("Punkte für eigene Aufgaben vergibt Mama oder Papa");
        String title = "Selbst ausgedacht " + UUID.randomUUID();
        kid.locator("input[name=title]").fill(title);
        kid.locator("input[name=date]").fill(today().toString());
        kid.locator("form.form button.primary").click();
        kid.waitForURL("**/board**");
        assertEquals(0, task(title).points);
        assertEquals(userId(KID), task(title).assignee.id);

        kid.navigate("/tasks/" + task(title).id);
        assertThat(kid.locator("a[href$='/edit']")).hasCount(0);
        assertThat(kid.locator("form[action$='/delete']")).hasCount(0);
        assertThat(kid.locator(".comment-form")).isVisible();
        assertThat(kid.locator("[data-photo-upload]")).isVisible();
    }
}
