package de.rabauer.familyboard;

import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.KID2;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.as;
import static de.rabauer.familyboard.TestSupport.userId;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskAttachment;
import de.rabauer.familyboard.service.AttachmentService;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;

/** Photos on tasks through the HTTP API: checks, permissions, thumbnails, files on disk. */
@QuarkusTest
public class PhotoTest {

    @Inject
    AttachmentService attachments;

    @Test
    void uploadStoresThePhotoAndAThumbnail() throws Exception {
        long id = task(KID);
        as(KID).header("Accept", "application/json")
                .multiPart("photos", "zimmer.jpg", TestImages.jpeg(1600, 1200), "image/jpeg")
                .post("/tasks/" + id + "/photos").then().statusCode(200);
        TaskAttachment photo = only(id);
        assertEquals("zimmer.jpg", photo.fileName);
        assertEquals("image/jpeg", photo.contentType);
        assertNotNull(photo.thumbName);
        assertTrue(Files.exists(attachments.dir().resolve(photo.storedName)));

        byte[] thumb = as(KID2).get("/photos/" + photo.id + "/thumb").then().statusCode(200)
                .contentType("image/jpeg")
                .header("Cache-Control", containsString("immutable"))
                .extract().asByteArray();
        BufferedImage image = TestImages.read(thumb);
        assertEquals(480, Math.max(image.getWidth(), image.getHeight()), "thumbnail is small");
        byte[] full = as(KID2).get("/photos/" + photo.id).then().statusCode(200).extract().asByteArray();
        assertEquals(1600, TestImages.read(full).getWidth(), "everyone in the family can look at it");

        as(KID).get("/tasks/" + id).then().statusCode(200).body(containsString("/photos/" + photo.id + "/thumb"));
        as(KID).get("/board").then().statusCode(200).body(containsString("card-cover"));
    }

    @Test
    void pngWithoutJavaScriptRedirectsBackToThePhotos() {
        long id = task(KID);
        as(KID).multiPart("photos", "bild.png", TestImages.png(300, 200), "image/png")
                .post("/tasks/" + id + "/photos").then().statusCode(303)
                .header("Location", containsString("/tasks/" + id + "#photos"));
        assertEquals("image/png", only(id).contentType);
    }

    @Test
    void onlyImagesAreAccepted() {
        long id = task(KID);
        as(KID).header("Accept", "application/json")
                .multiPart("photos", "virus.jpg", "<script>alert(1)</script>".getBytes(StandardCharsets.UTF_8), "image/jpeg")
                .post("/tasks/" + id + "/photos").then().statusCode(422).body(containsString("kein Bild"));
        assertEquals(0L, count(id));
    }

    @Test
    void onlyTheAssigneeCreatorAndParentsMayAddAndOnlyUploaderOrParentsDelete() {
        long id = task(KID);
        as(KID2).header("Accept", "application/json")
                .multiPart("photos", "x.jpg", TestImages.jpeg(50, 50), "image/jpeg")
                .post("/tasks/" + id + "/photos").then().statusCode(422);
        as(PARENT).header("Accept", "application/json")
                .multiPart("photos", "p.jpg", TestImages.jpeg(50, 50), "image/jpeg")
                .post("/tasks/" + id + "/photos").then().statusCode(200);
        TaskAttachment photo = only(id);

        as(KID).post("/photos/" + photo.id + "/delete").then().statusCode(422);
        as(PARENT).post("/photos/" + photo.id + "/delete").then().statusCode(303);
        assertEquals(0L, count(id));
        assertFalse(Files.exists(attachments.dir().resolve(photo.storedName)), "file removed");
        as(KID).get("/photos/" + photo.id).then().statusCode(422);
    }

    @Test
    void newTaskFormTakesPhotosAndDeletingTheTaskRemovesThem() {
        String title = "Mit Foto " + UUID.randomUUID();
        as(KID).multiPart("title", title).multiPart("date", today())
                .multiPart("photos", "a.jpg", TestImages.jpeg(200, 100), "image/jpeg")
                .multiPart("photos", "b.jpg", TestImages.jpeg(100, 200), "image/jpeg")
                .post("/tasks").then().statusCode(303);
        long id = QuarkusTransaction.requiringNew().call(() -> Task.<Task>find("title", title).firstResult().id);
        List<TaskAttachment> photos = list(id);
        assertEquals(2, photos.size());

        as(KID).post("/tasks/" + id + "/delete").then().statusCode(422);
        as(PARENT).post("/tasks/" + id + "/delete").then().statusCode(303);
        for (TaskAttachment photo : photos) {
            assertFalse(Files.exists(attachments.dir().resolve(photo.storedName)));
            assertFalse(Files.exists(attachments.dir().resolve(photo.thumbName)));
        }
    }

    @Test
    void approvalsShowTheProof() {
        long id = task(KID);
        as(KID).header("Accept", "application/json")
                .multiPart("photos", "beweis.jpg", TestImages.jpeg(120, 120), "image/jpeg")
                .post("/tasks/" + id + "/photos").then().statusCode(200);
        as(KID).header("Accept", "application/json").formParam("status", "DONE").formParam("order", "")
                .post("/tasks/" + id + "/move").then().statusCode(200);
        as(PARENT).get("/approvals").then().statusCode(200)
                .body(containsString("approval-photos"))
                .body(containsString("/photos/" + only(id).id + "/thumb"));
    }

    @Test
    void sniffingRecognisesImageFormats() throws Exception {
        Path dir = Files.createTempDirectory("sniff");
        Path webp = dir.resolve("x");
        Files.write(webp, new byte[] {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'});
        Path gif = dir.resolve("y");
        Files.write(gif, "GIF89a......".getBytes(StandardCharsets.US_ASCII));
        Path text = dir.resolve("z");
        Files.writeString(text, "hello world!");
        assertEquals("image/webp", sniff(webp));
        assertEquals("image/gif", sniff(gif));
        assertEquals(null, sniff(text));
    }

    private static String sniff(Path file) throws Exception {
        var method = AttachmentService.class.getDeclaredMethod("sniff", Path.class);
        method.setAccessible(true);
        return (String) method.invoke(null, file);
    }

    static String today() {
        return LocalDate.now(ZoneId.of("Europe/Berlin")).toString();
    }

    public static long task(String email) {
        String title = "Foto-Aufgabe " + UUID.randomUUID();
        as(email).formParam("title", title).formParam("assigneeId", userId(email)).formParam("date", today())
                .post("/tasks").then().statusCode(303);
        return QuarkusTransaction.requiringNew().call(() -> Task.<Task>find("title", title).firstResult().id);
    }

    public static List<TaskAttachment> list(long taskId) {
        return QuarkusTransaction.requiringNew().call(() -> {
            List<TaskAttachment> photos = TaskAttachment.list("task.id = ?1 order by id", taskId);
            photos.forEach(p -> p.uploader.id.longValue());
            return photos;
        });
    }

    static TaskAttachment only(long taskId) {
        List<TaskAttachment> photos = list(taskId);
        assertEquals(1, photos.size());
        return photos.get(0);
    }

    static long count(long taskId) {
        return list(taskId).size();
    }
}
