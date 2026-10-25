package de.rabauer.familyboard.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.as;
import static de.rabauer.familyboard.TestSupport.newKid;
import static de.rabauer.familyboard.TestSupport.userId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.FilePayload;
import com.microsoft.playwright.options.SelectOption;

import de.rabauer.familyboard.TestImages;
import de.rabauer.familyboard.model.Chore;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;

/** Duties first, then extras – as kids and parents see it in the browser. */
@QuarkusTest
class ExtrasE2eTest extends BrowserTest {

    @Test
    void kidSeesWhyExtrasAreLockedAsksAndGetsAYes() {
        String kidEmail = newKid("Mia");
        String duty = "Hausaufgaben " + UUID.randomUUID();
        as(PARENT).formParam("title", duty).formParam("assigneeId", userId(kidEmail)).formParam("points", 5)
                .formParam("date", today().toString()).post("/tasks").then().statusCode(303);

        // A parent adds an extra with a description, an example photo and "ask first" in the form.
        String extra = "Küche fegen " + UUID.randomUUID();
        Page parent = open(PARENT);
        parent.navigate("/chores/new");
        parent.locator("[data-title-input]").fill(extra);
        parent.locator("textarea[name=description]").fill("Boden sauber, Krümel im Müll, Besen zurück");
        parent.locator(".catalog-form input[type=file][name=photo]").setInputFiles(
                new FilePayload("sauber.jpg", "image/jpeg", TestImages.jpeg(1200, 900)));
        assertThat(parent.locator("[data-photo-previews] img")).hasCount(1);
        parent.locator("input[name=needsPermission]").check();
        parent.locator("form[data-catalog-form] button.primary").click();
        parent.waitForURL("**/chores?saved=**");
        Chore saved = QuarkusTransaction.requiringNew().call(() -> Chore.<Chore>find("title", extra).firstResult());
        assertTrue(saved.needsPermission);
        assertEquals("Boden sauber, Krümel im Müll, Besen zurück", saved.description);

        // The kid: locked, with the open duty listed.
        Page kid = open(kidEmail);
        kid.navigate("/chores");
        assertThat(kid.locator("[data-extra-lock]")).containsText("Erst deine Pflichtaufgaben: noch 1 offen");
        assertThat(kid.locator("[data-extra-lock]")).containsText(duty);
        Locator tile = kid.locator(".tile", new Page.LocatorOptions().setHasText(extra));
        assertThat(tile).containsText("So sieht fertig aus: Boden sauber, Krümel im Müll, Besen zurück");
        assertThat(tile.locator("img")).isVisible();
        assertThat(tile.locator("button")).hasText("🙋 Darf ich?");
        assertThat(tile.locator("button")).isDisabled();

        // Duty done and approved: the extras open up.
        long dutyId = task(duty).id;
        kid.navigate("/tasks/" + dutyId);
        kid.locator("[data-task-step] button", new Page.LocatorOptions().setHasText("Jetzt starten")).click(FORCE);
        assertThat(kid.locator(".chip.status-DOING")).isVisible();
        kid.locator("[data-task-step] button", new Page.LocatorOptions().setHasText("Fertig")).click();
        assertThat(kid.locator(".chip.status-DONE")).isVisible(new com.microsoft.playwright.assertions.LocatorAssertions.IsVisibleOptions().setTimeout(8000));
        kid.navigate("/chores");
        assertThat(kid.locator("[data-extra-lock]")).containsText("wartet auf Freigabe");
        parent.navigate("/approvals");
        parent.locator(".approval-list li", new Page.LocatorOptions().setHasText(duty)).locator("button.ok").click();
        kid.navigate("/chores");
        assertThat(kid.locator("[data-extra-open]")).isVisible();

        // Asking, and the parent's yes.
        kid.locator(".tile", new Page.LocatorOptions().setHasText(extra)).locator("button").click();
        assertThat(kid.locator(".note.success")).containsText("Gefragt!");
        assertThat(kid.locator("[data-extra-lock]")).containsText("Du hast schon gefragt");
        parent.navigate("/approvals");
        assertThat(parent.locator("nav.tabs .badge")).isVisible();
        Locator request = parent.locator("#requests li", new Page.LocatorOptions().setHasText(extra));
        assertThat(request).containsText("Mia");
        request.locator("button.ok").click();
        assertThat(parent.locator("#requests")).hasCount(0);

        kid.navigate("/board");
        assertThat(card(kid, extra).locator(".chip.extra")).hasText("✨ Extra");
        card(kid, extra).locator("a.title").click();
        assertThat(kid.locator(".description")).containsText("So sieht fertig aus");
        assertThat(kid.locator(".extra-example img")).isVisible();
        kid.locator(".extra-example a.photo").click();
        assertThat(kid.locator(".viewer")).isVisible();
        kid.keyboard().press("Escape");

        // One at a time: everything is locked again while this extra is open.
        kid.navigate("/chores");
        assertThat(kid.locator("[data-extra-lock]")).containsText("Erst dein Extra fertig machen");
    }

    @Test
    void parentReusesAnEarlierTaskAndCanUntickDuty() {
        String earlier = "Trompete üben " + UUID.randomUUID();
        as(PARENT).contentType("application/x-www-form-urlencoded; charset=UTF-8")
                .formParam("title", earlier).formParam("assigneeId", userId(newKid("Tom"))).formParam("points", 7)
                .formParam("duration", 25).formParam("emoji", "🎺").formParam("description", "Tonleitern zuerst")
                .formParam("primaryChoice", "1").formParam("time", "17:30")
                .formParam("date", today().minusDays(3).toString()).post("/tasks").then().statusCode(303);

        Page parent = open(PARENT);
        parent.navigate("/tasks/new?date=" + today());
        assertThat(parent.locator("input[name=primary]")).isChecked();
        parent.locator("[data-recent] .recent-chip", new Page.LocatorOptions().setHasText(earlier)).click();
        assertThat(parent.locator("input[name=title]")).hasValue(earlier);
        assertThat(parent.locator("input[name=points]")).hasValue("7");
        assertThat(parent.locator("input[name=time]")).hasValue("17:30");
        assertThat(parent.locator("textarea[name=description]")).hasValue("Tonleitern zuerst");
        assertThat(parent.locator("input[name=primary]")).not().isChecked();
        assertThat(parent.locator(".emoji-pick:not(.duration-pick) [data-custom-emoji]")).hasValue("🎺");
        assertThat(parent.locator("[data-custom-duration]")).hasValue("25");
        assertThat(parent.locator("input[name=date]")).hasValue(today().toString());

        parent.locator("select[name=assigneeId]").selectOption(new SelectOption().setLabel("Kid2"));
        parent.locator("form.form button.primary").click();
        parent.waitForURL("**/board**");
        de.rabauer.familyboard.model.Task created = QuarkusTransaction.requiringNew().call(() -> de.rabauer.familyboard.model.Task
                .<de.rabauer.familyboard.model.Task>find("title = ?1 and date = ?2", earlier, today()).firstResult());
        assertEquals("🎺", created.emoji);
        assertEquals(Integer.valueOf(25), created.durationMinutes);
        assertFalse(created.primary);
        assertEquals(7, created.points);
    }
}
