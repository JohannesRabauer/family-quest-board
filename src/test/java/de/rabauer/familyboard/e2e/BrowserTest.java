package de.rabauer.familyboard.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.net.URL;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.options.ColorScheme;

import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.security.DevAuthMechanism;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.common.http.TestHTTPResource;

/**
 * Base for browser tests: a headless Chromium against the running test app. Each {@link #open}
 * gives a fresh browser session logged in as the given family member (dev login header). Every
 * test fails when a page throws an uncaught JavaScript error.
 */
abstract class BrowserTest {

    static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

    /** For buttons with an endless "breathing" animation, which never count as stable. */
    static final Locator.ClickOptions FORCE = new Locator.ClickOptions().setForce(true);

    private static Playwright playwright;
    private static Browser browser;

    @TestHTTPResource("/")
    URL base;

    private final List<BrowserContext> contexts = new ArrayList<>();
    private final List<String> pageErrors = new ArrayList<>();
    private final java.util.Set<Page> dismissNext = java.util.concurrent.ConcurrentHashMap.newKeySet();

    @BeforeAll
    static void startBrowser() {
        if (playwright == null) {
            playwright = Playwright.create();
            browser = playwright.chromium().launch(new BrowserType.LaunchOptions().setHeadless(true));
        }
    }

    @AfterAll
    static void keepBrowser() {
        // Shared by all browser test classes; closed when the JVM ends.
    }

    @AfterEach
    void closeContexts() {
        contexts.forEach(BrowserContext::close);
        contexts.clear();
        List<String> errors = new ArrayList<>(pageErrors);
        pageErrors.clear();
        assertEquals(List.of(), errors, "JavaScript errors on the page");
    }

    Page open(String email) {
        return open(email, new Browser.NewContextOptions());
    }

    Page openMobile(String email, ColorScheme scheme) {
        return open(email, new Browser.NewContextOptions()
                .setViewportSize(375, 812).setIsMobile(true).setHasTouch(true).setColorScheme(scheme));
    }

    Page open(String email, Browser.NewContextOptions options) {
        BrowserContext context = browser.newContext(options
                .setBaseURL(base.toString())
                .setExtraHTTPHeaders(Map.of(DevAuthMechanism.HEADER, email))
                .setLocale("de-DE")
                .setTimezoneId(ZONE.getId()));
        context.setDefaultTimeout(10_000);
        contexts.add(context);
        Page page = context.newPage();
        page.onPageError(error -> pageErrors.add(page.url() + ": " + error));
        page.onDialog(dialog -> {
            if (dismissNext.remove(page)) {
                dialog.dismiss();
            } else {
                dialog.accept();
            }
        });
        return page;
    }

    /** Confirmation dialogs are accepted; this answers the next one with "Cancel". */
    void dismissNextDialog(Page page) {
        dismissNext.add(page);
    }

    /**
     * Drags a card with real mouse moves, the way SortableJS expects them. It grabs the card near its
     * bottom-left edge, because drags that start on the title link are ignored on purpose.
     */
    static void drag(Page page, Locator from, Locator to) {
        from.scrollIntoViewIfNeeded();
        var start = from.boundingBox();
        var end = to.boundingBox();
        double x0 = start.x + 8;
        double y0 = start.y + start.height - 6;
        double x1 = end.x + end.width / 2;
        double y1 = end.y + Math.min(end.height / 2, 40);
        page.mouse().move(x0, y0);
        page.mouse().down();
        for (int i = 1; i <= 20; i++) {
            page.mouse().move(x0 + (x1 - x0) * i / 20, y0 + (y1 - y0) * i / 20);
            page.waitForTimeout(15);
        }
        page.mouse().up();
    }

    static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    static Locator card(Page page, String title) {
        return page.locator(".card[data-title=\"" + title + "\"]");
    }

    static Locator column(Page page, String status) {
        return page.locator(".card-list[data-status=\"" + status + "\"]");
    }

    /** The task with this title, with its assignee loaded. */
    static Task task(String title) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Task task = Task.find("title", title).firstResult();
            assertNotNull(task, "task " + title);
            task.assignee.id.longValue();
            return task;
        });
    }

    /** Waits for the server to finish handling a fetch the page sent (e.g. after a click). */
    static void settle(Page page) {
        page.waitForLoadState();
        page.waitForTimeout(300);
    }
}
