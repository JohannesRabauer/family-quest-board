package de.rabauer.familyboard.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.KID2;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.Response;
import com.microsoft.playwright.options.ColorScheme;

import de.rabauer.familyboard.model.AppUser;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;

/** Every page loads in a real browser for kids and parents, on a desktop and on a phone. */
@QuarkusTest
class PagesE2eTest extends BrowserTest {

    static final List<String> KID_PAGES = List.of("/board", "/family", "/chores", "/shop", "/points", "/me",
            "/tasks/new", "/tasks/new?backlog=true", "/board?date=2030-01-01");
    static final List<String> PARENT_PAGES = List.of("/board", "/family", "/chores", "/shop", "/points", "/me",
            "/tasks/new", "/admin", "/approvals", "/chores/new", "/shop/new");

    @ParameterizedTest
    @ValueSource(strings = {KID, PARENT})
    void everyPageWorksOnDesktop(String email) {
        Page page = open(email);
        for (String path : PARENT.equals(email) ? PARENT_PAGES : KID_PAGES) {
            Response response = page.navigate(path);
            assertEquals(200, response.status(), path);
            assertThat(page.locator(".topbar .brand")).isVisible();
            assertThat(page).hasTitle(java.util.regex.Pattern.compile("Familien-Quest"));
            assertCssAndScriptsLoaded(page, path);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {KID, PARENT})
    void everyPageFitsAPhoneInDarkMode(String email) {
        Page page = openMobile(email, ColorScheme.DARK);
        for (String path : PARENT.equals(email) ? PARENT_PAGES : KID_PAGES) {
            page.navigate(path);
            int overflow = ((Number) page.evaluate("document.documentElement.scrollWidth - window.innerWidth")).intValue();
            assertTrue(overflow <= 1, path + " scrolls sideways by " + overflow + "px");
            String background = (String) page.evaluate("getComputedStyle(document.body).backgroundColor");
            assertTrue(isDark(background), path + " is not dark: " + background);
        }
    }

    @Test
    void assetsAreVersionedSoDeploysReachTheBrowser() {
        Page page = open(KID);
        page.navigate("/board");
        String css = page.locator("link[rel=stylesheet]").getAttribute("href");
        assertTrue(css.matches("/css/app\\.css\\?v=\\w+"), css);
        for (Object src : (List<?>) page.evaluate("[...document.scripts].map(s => s.getAttribute('src')).filter(Boolean)")) {
            assertTrue(src.toString().contains("?v="), "unversioned script " + src);
        }
    }

    @Test
    void languageSwitchInTheHeader() {
        Page page = open(KID2);
        try {
            page.navigate("/board");
            assertThat(page.locator("nav.tabs")).containsText("Mein Tag");
            page.locator(".lang-switch button").click();
            assertThat(page.locator("nav.tabs")).containsText("My day");
            assertThat(page.locator(".column").first()).containsText("To do");
            page.locator(".lang-switch button").click();
            assertThat(page.locator("nav.tabs")).containsText("Mein Tag");
        } finally {
            QuarkusTransaction.requiringNew().run(() -> AppUser.findByEmail(KID2).orElseThrow().locale = "de");
        }
    }

    @Test
    void themeCanBeChosenOnTheSettingsPage() {
        Page page = open(KID);
        page.navigate("/me");
        page.locator("[data-theme-value=dark]").click();
        assertThat(page.locator("html")).hasAttribute("data-theme", "dark");
        page.navigate("/board");
        assertThat(page.locator("html")).hasAttribute("data-theme", "dark");
        assertTrue(isDark((String) page.evaluate("getComputedStyle(document.body).backgroundColor")));
        page.navigate("/me");
        page.locator("[data-theme-value=light]").click();
        assertThat(page.locator("html")).hasAttribute("data-theme", "light");
        page.locator("[data-theme-value=auto]").click();
        assertThat(page.locator("html")).not().hasAttribute("data-theme", "light");
    }

    @Test
    void kidsAreKeptOutOfParentPages() {
        Page page = open(KID);
        for (String path : List.of("/admin", "/approvals", "/chores/new", "/shop/new")) {
            assertEquals(403, page.navigate(path).status(), path);
        }
        page.navigate("/board");
        assertThat(page.locator("a[href='/admin']")).hasCount(0);
    }

    @Test
    void unknownTaskShowsAFriendlyError() {
        Page page = open(KID);
        Response response = page.navigate("/tasks/999999");
        assertTrue(response.status() >= 400 && response.status() < 500, "status " + response.status());
        assertThat(page.locator("body")).not().containsText("Exception");
    }

    private static void assertCssAndScriptsLoaded(Page page, String path) {
        Object styled = page.evaluate("getComputedStyle(document.querySelector('.topbar')).display");
        assertTrue(!"inline".equals(styled), path + ": stylesheet not applied");
        assertEquals(Boolean.TRUE, page.evaluate("typeof window.fqb === 'object' && typeof window.fqb.startTimer === 'function'"),
                path + ": scripts not loaded");
    }

    private static boolean isDark(String rgb) {
        String[] parts = rgb.replaceAll("[^0-9,]", "").split(",");
        int sum = Integer.parseInt(parts[0]) + Integer.parseInt(parts[1]) + Integer.parseInt(parts[2]);
        return sum < 3 * 90;
    }
}
