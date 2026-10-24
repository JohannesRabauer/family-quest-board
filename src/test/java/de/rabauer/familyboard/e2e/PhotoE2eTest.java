package de.rabauer.familyboard.e2e;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.FilePayload;

import de.rabauer.familyboard.PhotoTest;
import de.rabauer.familyboard.TestImages;
import de.rabauer.familyboard.model.TaskAttachment;
import de.rabauer.familyboard.service.AttachmentService;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/** Adding, looking at and deleting photos in the browser. */
@QuarkusTest
class PhotoE2eTest extends BrowserTest {

    @Inject
    AttachmentService attachments;

    @Test
    void kidAddsPhotosLooksAtThemAndDeletesOne() throws Exception {
        long id = PhotoTest.task(KID);
        Page kid = open(KID);
        kid.navigate("/tasks/" + id);
        assertThat(kid.locator(".photos-empty")).isVisible();

        // A big camera photo is shrunk in the browser before it is sent.
        kid.locator("[data-photo-upload] input[type=file]").setInputFiles(new FilePayload[] {
            new FilePayload("kamera.jpg", "image/jpeg", TestImages.jpeg(4000, 3000)),
            new FilePayload("klein.png", "image/png", TestImages.png(400, 300))});
        assertThat(kid.locator("#photos .photo-grid a.photo")).hasCount(2, new com.microsoft.playwright.assertions.LocatorAssertions.HasCountOptions().setTimeout(15_000));
        assertThat(kid.locator(".toast.gold")).containsText("Foto gespeichert");
        assertThat(kid.locator("#photos .count")).hasText("2");
        assertThat(kid.locator(".photos-empty")).hasCount(0);

        List<TaskAttachment> photos = PhotoTest.list(id);
        TaskAttachment big = photos.stream().filter(p -> p.fileName.startsWith("kamera")).findFirst().orElseThrow();
        BufferedImage stored = TestImages.read(Files.readAllBytes(attachments.dir().resolve(big.storedName)));
        assertEquals(1920, Math.max(stored.getWidth(), stored.getHeight()), "shrunk to 1920px");
        assertTrue(big.size < 1_500_000, "small upload: " + big.size);

        // Thumbnails really load.
        kid.locator("#photos a.photo img").first().scrollIntoViewIfNeeded();
        kid.waitForCondition(() -> (Boolean) kid.evaluate("[...document.querySelectorAll('#photos a.photo img')].every(i => i.complete && i.naturalWidth > 0)"));

        // The viewer: big picture, counter, arrows, keyboard, close.
        kid.locator("#photos a.photo").first().click();
        assertThat(kid.locator(".viewer")).isVisible();
        assertThat(kid.locator(".viewer-count")).hasText("1 / 2");
        assertThat(kid.locator(".viewer-caption")).containsText("Kid");
        kid.waitForCondition(() -> (Boolean) kid.evaluate("document.querySelector('.viewer-stage img').naturalWidth >= 400"));
        kid.locator(".viewer-next").click();
        assertThat(kid.locator(".viewer-count")).hasText("2 / 2");
        kid.keyboard().press("ArrowRight");
        assertThat(kid.locator(".viewer-count")).hasText("1 / 2");
        kid.keyboard().press("Escape");
        assertThat(kid.locator(".viewer")).hasCount(0);

        // Deleting asks first.
        kid.locator("#photos a.photo").first().click();
        dismissNextDialog(kid);
        kid.locator(".viewer-delete").click();
        assertEquals(2, PhotoTest.list(id).size());
        kid.locator(".viewer-delete").click();
        assertThat(kid.locator("#photos .photo-grid a.photo")).hasCount(1);
        assertEquals(1, PhotoTest.list(id).size());
        assertFalse(Files.exists(attachments.dir().resolve(photos.get(0).storedName)));
    }

    @Test
    void theFirstPhotoBecomesTheCardCover() {
        long id = PhotoTest.task(KID);
        Page kid = open(KID);
        kid.navigate("/tasks/" + id);
        kid.locator("[data-photo-upload] input[type=file]").setInputFiles(
                new FilePayload("cover.jpg", "image/jpeg", TestImages.jpeg(800, 600)));
        assertThat(kid.locator("#photos a.photo")).hasCount(1);

        kid.navigate("/board");
        String title = kid.locator(".card[data-id='" + id + "']").getAttribute("data-title");
        assertThat(card(kid, title).locator("img.card-cover")).isVisible();
        assertThat(card(kid, title)).containsText("📷 1");
        kid.waitForCondition(() -> (Boolean) kid.evaluate("document.querySelector(\".card[data-id='" + id + "'] img.card-cover\").naturalWidth > 0"));
        // The card can still be moved with the arrow.
        card(kid, title).locator(".advance").click(FORCE);
        assertThat(column(kid, "DOING").locator(".card[data-id='" + id + "']")).hasCount(1);
    }

    @Test
    void photosCanBeAddedWhenCreatingATask() {
        String title = "Neu mit Fotos " + UUID.randomUUID();
        Page parent = open(PARENT);
        parent.navigate("/tasks/new");
        parent.locator("input[name=title]").fill(title);
        parent.locator("input[name=date]").fill(today().toString());
        parent.locator(".photo-field input[type=file]").setInputFiles(new FilePayload[] {
            new FilePayload("so-soll-es-aussehen.jpg", "image/jpeg", TestImages.jpeg(3000, 2000)),
            new FilePayload("zwei.jpg", "image/jpeg", TestImages.jpeg(300, 300))});
        assertThat(parent.locator("[data-photo-previews] img")).hasCount(2);
        assertThat(parent.locator("form.form button.primary")).isEnabled();
        parent.locator("form.form button.primary").click();
        parent.waitForURL("**/board**");

        long id = task(title).id;
        List<TaskAttachment> photos = PhotoTest.list(id);
        assertEquals(2, photos.size());
        parent.navigate("/tasks/" + id);
        assertThat(parent.locator("#photos a.photo")).hasCount(2);
    }

    @Test
    void parentsSeeThePhotosWhenApproving() {
        long id = PhotoTest.task(KID);
        Page kid = open(KID);
        kid.navigate("/tasks/" + id);
        kid.locator("[data-photo-upload] input[type=file]").setInputFiles(
                new FilePayload("aufgeraeumt.jpg", "image/jpeg", TestImages.jpeg(900, 700)));
        assertThat(kid.locator("#photos a.photo")).hasCount(1);
        de.rabauer.familyboard.TestSupport.as(KID).header("Accept", "application/json").formParam("status", "DONE")
                .formParam("order", "").post("/tasks/" + id + "/move").then().statusCode(200);

        Page parent = openMobile(PARENT, com.microsoft.playwright.options.ColorScheme.LIGHT);
        parent.navigate("/approvals");
        var item = parent.locator(".approval-list li:has(a[href='/tasks/" + id + "'])");
        assertThat(item.locator(".approval-photos a.photo")).hasCount(1);
        item.locator(".approval-photos a.photo").click();
        assertThat(parent.locator(".viewer")).isVisible();
        assertThat(parent.locator(".viewer-delete")).isHidden();
        parent.locator(".viewer-close").click();
        assertThat(parent.locator(".viewer")).hasCount(0);
        item.locator("button.ok").click();
        assertThat(parent.locator(".approval-list li:has(a[href='/tasks/" + id + "'])")).hasCount(0);
    }
}
