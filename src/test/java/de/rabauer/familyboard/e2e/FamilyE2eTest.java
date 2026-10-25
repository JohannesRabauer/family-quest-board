package de.rabauer.familyboard.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static de.rabauer.familyboard.TestSupport.KID2;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.userId;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.Reward;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.service.PointsService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/** Catalog, shop, points and family members, as parents and kids use them. */
@QuarkusTest
class FamilyE2eTest extends BrowserTest {

    @Inject
    PointsService points;

    @Test
    void starterTasksAreInTheCatalogWithTheirLength() {
        Page kid = open(KID2);
        kid.navigate("/chores");
        for (String[] starter : new String[][] {{"Gitarre spielen", "15"}, {"Lernen", "30"}, {"10-Finger-Schreiben üben", "10"}}) {
            Locator tile = kid.locator(".tile", new Page.LocatorOptions().setHas(kid.locator("h2", new Page.LocatorOptions()
                    .setHasText(java.util.regex.Pattern.compile("^" + starter[0] + "$")))));
            assertThat(tile).hasCount(1);
            assertThat(tile).containsText("⏱️ " + starter[1] + " Min.");
        }
    }

    @Test
    void parentAddsAChoreWithOwnSymbolAndLengthKidPicksItThenItIsHidden() {
        String title = "Fenster putzen " + UUID.randomUUID();
        Page parent = open(PARENT);
        parent.navigate("/chores/new");
        parent.locator("[data-title-input]").fill(title);
        assertThat(parent.locator("[data-preview-title]")).hasText(title);
        parent.locator("[data-custom-emoji]").fill("🪟");
        assertThat(parent.locator("[data-preview-emoji]")).hasText("🪟");
        parent.locator("[data-value-input]").fill("10");
        parent.locator("button[data-step='5']").click();
        assertThat(parent.locator("[data-preview-value]")).hasText("15");
        parent.locator("[data-custom-duration]").fill("20");
        parent.locator("form[data-catalog-form] button.primary").click();
        parent.waitForURL("**/chores?saved=**");

        Chore chore = QuarkusTransaction.requiringNew().call(() -> Chore.<Chore>find("title", title).firstResult());
        assertEquals("🪟", chore.emoji);
        assertEquals(15, chore.points);
        assertEquals(Integer.valueOf(20), chore.durationMinutes);
        assertThat(parent.locator(".tile.just-saved")).containsText("20 Min.");

        Page kid = open(de.rabauer.familyboard.TestSupport.newKid("Fenster"));
        kid.navigate("/chores");
        kid.locator(".tile", new Page.LocatorOptions().setHasText(title)).locator("form button").click();
        kid.waitForURL("**/board?picked=**");
        assertThat(kid.locator(".confetti")).hasCount(1);
        assertThat(card(kid, title).locator(".duration-chip")).containsText("20");
        Task picked = task(title);
        assertEquals(15, picked.points);
        assertEquals(Integer.valueOf(20), picked.durationMinutes);

        parent.navigate("/chores/" + chore.id + "/edit");
        assertThat(parent.locator(".duration-pick [data-custom-duration]")).hasValue("20");
        parent.locator("input[name=active]").uncheck();
        parent.locator("form[data-catalog-form] button.primary").click();
        kid.navigate("/chores");
        assertThat(kid.locator(".tile", new Page.LocatorOptions().setHasText(title)).locator("form")).hasCount(0);

        parent.navigate("/chores/" + chore.id + "/edit");
        parent.locator(".delete-form button").click();
        parent.waitForURL("**/chores");
        assertEquals(0L, QuarkusTransaction.requiringNew().call(() -> Chore.count("title", title)));
    }

    @Test
    void bonusRedeemConfirmAndDecline() {
        String reward = "Kino " + UUID.randomUUID();
        Page parent = open(PARENT);
        parent.navigate("/shop/new");
        parent.locator("[data-title-input]").fill(reward);
        parent.locator("[data-value-input]").fill("12");
        parent.locator("form[data-catalog-form] button.primary").click();
        parent.waitForURL("**/shop?saved=**");

        // A bonus, then a penalty, both visible in the kid's history.
        int start = balance(KID2);
        parent.navigate("/points?user=" + userId(KID2));
        parent.locator("input[name=delta]").fill("30");
        parent.locator("input[name=note]").fill("Toll geholfen");
        parent.locator("form[action='/points/adjust'] button").click();
        assertThat(parent.locator(".big-number")).hasText(String.valueOf(start + 30));
        parent.locator("input[name=delta]").fill("-4");
        parent.locator("form[action='/points/adjust'] button").click();
        assertThat(parent.locator(".big-number")).hasText(String.valueOf(start + 26));
        assertThat(parent.locator(".ledger")).containsText("Toll geholfen");
        assertThat(parent.locator(".ledger li.minus").first()).containsText("-4");

        Page kid = open(KID2);
        kid.navigate("/shop");
        Locator tile = kid.locator(".tile", new Page.LocatorOptions().setHasText(reward));
        assertThat(tile.locator("button")).isEnabled();
        tile.locator("button").click();
        kid.waitForURL("**/shop?redeemed=true");
        assertThat(kid.locator(".note.success")).isVisible();
        assertThat(kid.locator("main")).containsText("−12");
        assertEquals(start + 26 - 12, balance(KID2), "points are held back while waiting");

        parent.navigate("/approvals");
        parent.locator(".approval-list li", new Page.LocatorOptions().setHasText(reward)).locator("button.ok").click();
        assertThat(parent.locator(".approval-list li", new Page.LocatorOptions().setHasText(reward))).hasCount(0);
        assertEquals(start + 14, balance(KID2));

        kid.navigate("/shop");
        kid.locator(".tile", new Page.LocatorOptions().setHasText(reward)).locator("button").click();
        parent.navigate("/approvals");
        parent.locator(".approval-list li", new Page.LocatorOptions().setHasText(reward)).locator("button.ghost").click();
        assertEquals(start + 14, balance(KID2), "a declined wish gives the points back");

        // Too expensive rewards cannot be bought.
        QuarkusTransaction.requiringNew().run(() -> Reward.<Reward>find("title", reward).firstResult().cost = 100_000);
        kid.navigate("/shop");
        assertThat(kid.locator(".tile", new Page.LocatorOptions().setHasText(reward)).locator("button")).isDisabled();
    }

    @Test
    void parentAddsAFamilyMemberWhoFinishesTheirWholeDay() {
        String email = "new-" + UUID.randomUUID() + "@example.com";
        Page parent = open(PARENT);
        parent.navigate("/admin");
        Locator add = parent.locator("form[action='/admin/users']");
        add.locator("input[name=email]").fill(email);
        String name = "Neu-" + UUID.randomUUID().toString().substring(0, 6);
        add.locator("input[name=displayName]").fill(name);
        add.locator("select[name=role]").selectOption("CHILD");
        add.locator("button").click();
        assertThat(parent.locator("#users")).containsText(email);

        Page newKid = open(email);
        newKid.navigate("/board");
        assertThat(newKid.locator(".greeting h1")).containsText(name);

        String title = "Einzige Aufgabe " + UUID.randomUUID();
        TaskE2eTest.createFor(parent, title, null, null, name);
        newKid.reload();
        card(newKid, title).locator(".advance").click(FORCE);
        assertThat(column(newKid, "DOING").locator(".card")).hasCount(1);
        assertThat(card(newKid, title).locator(".advance")).isEnabled();
        card(newKid, title).locator(".advance").click(FORCE);
        // Everything done today: the big celebration and a glowing progress bar.
        assertThat(newKid.locator(".celebration")).isVisible();
        assertThat(newKid.locator(".board-head .progress")).hasClass(java.util.regex.Pattern.compile("complete"));

        // Deactivated members cannot sign in any more.
        long id = QuarkusTransaction.requiringNew().call(() -> AppUser.findByEmail(email).orElseThrow().id);
        parent.navigate("/admin");
        Locator row = parent.locator("form[action='/admin/users/" + id + "']");
        row.locator("input[name=active]").uncheck();
        row.locator("button").click();
        assertFalse(QuarkusTransaction.requiringNew().call(() -> AppUser.findByEmail(email).orElseThrow().active));
        Page gone = open(email);
        assertEquals(403, gone.navigate("/board").status());
        assertThat(gone.locator("body")).containsText("Kein Zutritt");
    }

    @Test
    void approvalsAreReadableOnAPhone() {
        String title = "Eine ziemlich lange Aufgabe zum Freigeben " + UUID.randomUUID();
        de.rabauer.familyboard.TestSupport.as(KID2).formParam("title", title).formParam("duration", 15)
                .formParam("date", today().toString()).post("/tasks").then().statusCode(303);
        long id = task(title).id;
        de.rabauer.familyboard.TestSupport.as(KID2).header("Accept", "application/json").formParam("status", "DONE")
                .formParam("order", "").post("/tasks/" + id + "/move").then().statusCode(200);

        Page parent = openMobile(PARENT, com.microsoft.playwright.options.ColorScheme.LIGHT);
        parent.navigate("/approvals");
        Locator item = parent.locator(".approval-list li", new Page.LocatorOptions().setHasText(title));
        assertThat(item.locator(".approval-meta")).containsText("15 Min.");
        // The title gets the full width and the buttons share a row below it, each on one line.
        item.evaluate("el => Promise.all(el.getAnimations({ subtree: true }).map(a => a.finished))");
        assertTrue(item.locator(".approval-title").boundingBox().width > 220, "title is squeezed");
        for (Locator button : item.locator(".approval-actions .btn").all()) {
            assertTrue(button.boundingBox().height < 50, "button text wraps: " + button.textContent());
        }
        assertEquals(0, ((Number) parent.evaluate("document.documentElement.scrollWidth - innerWidth")).intValue());
        item.locator("button.ok").click();
        assertThat(parent.locator(".approval-list li", new Page.LocatorOptions().setHasText(title))).hasCount(0);
    }

    int balance(String email) {
        return QuarkusTransaction.requiringNew().call(() -> points.available(AppUser.findByEmail(email).orElseThrow()));
    }
}
