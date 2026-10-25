package de.rabauer.familyboard;

import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.as;
import static de.rabauer.familyboard.TestSupport.newKid;
import static de.rabauer.familyboard.TestSupport.userId;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.ChoreRequest;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskTemplate;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;

/** Duties first, one extra at a time, asking first, and what an extra brings along. */
@QuarkusTest
class ExtrasTest {

    static final ZoneId ZONE = ZoneId.of("Europe/Berlin");

    @Test
    void extrasUnlockOnlyWhenTodaysDutiesAreApproved() {
        String kid = newKid("Lena");
        long chore = chore("Tisch decken " + UUID.randomUUID(), false, "Teller, Gläser und Besteck für alle");
        long duty = task(PARENT, kid, "Zimmer aufräumen " + UUID.randomUUID(), null);
        task(PARENT, kid, "Kann man machen " + UUID.randomUUID(), false);
        task(PARENT, kid, "Morgen " + UUID.randomUUID(), null, LocalDate.now(ZONE).plusDays(1).toString());

        // An open duty blocks extras; tasks that are no duty or for another day do not.
        as(kid).post("/chores/" + chore + "/pick").then().statusCode(422).body(containsString("Erst alle Pflichtaufgaben"));
        as(kid).get("/chores").then().statusCode(200)
                .body(containsString("noch 1 offen"))
                .body(containsString("Zimmer aufräumen"))
                .body(not(containsString("Kann man machen")))
                .body(containsString("disabled"));

        // "Finished" means approved, not just moved to Done.
        advance(kid, duty);
        advance(kid, duty);
        as(kid).post("/chores/" + chore + "/pick").then().statusCode(422);
        as(PARENT).post("/tasks/" + duty + "/approve").then().statusCode(303);
        as(kid).get("/chores").then().statusCode(200).body(containsString("such dir ein Extra aus"));

        as(kid).post("/chores/" + chore + "/pick").then().statusCode(303);
        Task extra = QuarkusTransaction.requiringNew().call(() -> {
            Task t = Task.<Task>find("assignee.email = ?1 and chore.id = ?2", kid, chore).firstResult();
            t.chore.title.length();
            return t;
        });
        assertNotNull(extra);
        assertFalse(extra.primary, "extras are never duties");
        assertEquals("Teller, Gläser und Besteck für alle", extra.description);
        as(kid).get("/tasks/" + extra.id).then().statusCode(200).body(containsString("So sieht fertig aus"));

        // One extra at a time: the next one only after this one is approved.
        long second = chore("Blumen gießen " + UUID.randomUUID(), false, null);
        as(kid).post("/chores/" + second + "/pick").then().statusCode(422).body(containsString("nur ein Extra"));
        advance(kid, extra.id);
        advance(kid, extra.id);
        as(kid).post("/chores/" + second + "/pick").then().statusCode(422);
        as(PARENT).post("/tasks/" + extra.id + "/approve").then().statusCode(303);
        as(kid).post("/chores/" + second + "/pick").then().statusCode(303);
    }

    @Test
    void someExtrasNeedAParentsYes() {
        String kid = newKid("Max");
        String title = "Beim Kochen helfen " + UUID.randomUUID();
        long chore = chore(title, true, null);
        as(kid).post("/chores/" + chore + "/pick").then().statusCode(422).body(containsString("erst fragen"));
        as(kid).get("/chores").then().statusCode(200).body(containsString("Darf ich?"));

        as(kid).post("/chores/" + chore + "/ask").then().statusCode(303);
        as(kid).post("/chores/" + chore + "/ask").then().statusCode(422).body(containsString("schon gefragt"));
        as(kid).get("/chores").then().statusCode(200).body(containsString("warte auf Mama oder Papa"));
        as(KID).post("/approvals/requests/" + request(kid) + "/allow").then().statusCode(403);

        as(PARENT).get("/approvals").then().statusCode(200).body(containsString("Extra-Wünsche")).body(containsString(title));
        as(PARENT).post("/approvals/requests/" + request(kid) + "/decline").then().statusCode(303);
        assertNull(requestOrNull(kid));
        as(kid).get("/board").then().statusCode(200).body(not(containsString(title)));

        as(kid).post("/chores/" + chore + "/ask").then().statusCode(303);
        as(PARENT).post("/approvals/requests/" + request(kid) + "/allow").then().statusCode(303);
        as(kid).get("/board").then().statusCode(200).body(containsString(title)).body(containsString("✨ Extra"));
        assertNull(requestOrNull(kid));
        // Kids cannot ask for extras that need no permission (they just take them).
        long free = chore("Frei " + UUID.randomUUID(), false, null);
        as(kid).post("/chores/" + free + "/ask").then().statusCode(422);
    }

    @Test
    void dutyFlagForTasksAndSeries() {
        long duty = task(PARENT, KID, "Pflicht " + UUID.randomUUID(), null);
        long optional = task(PARENT, KID, "Freiwillig " + UUID.randomUUID(), false);
        assertTrue(load(duty).primary, "parents' tasks are duties by default");
        assertFalse(load(optional).primary);
        String own = "Eigene " + UUID.randomUUID();
        as(KID).formParam("title", own).formParam("primaryChoice", "1").formParam("primary", "true")
                .formParam("date", LocalDate.now(ZONE).toString()).post("/tasks").then().statusCode(303);
        assertFalse(QuarkusTransaction.requiringNew().call(() -> Task.<Task>find("title", own).firstResult().primary),
                "kids' own tasks are never duties");

        as(KID).get("/board").then().statusCode(200).body(containsString("Keine Pflicht"));
        as(PARENT).formParam("title", load(duty).title).formParam("assigneeId", userId(KID)).formParam("points", 5)
                .formParam("primaryChoice", "1").formParam("date", LocalDate.now(ZONE).toString())
                .post("/tasks/" + duty).then().statusCode(303);
        assertFalse(load(duty).primary);
        as(PARENT).get("/tasks/" + duty + "/history").then().body(containsString("Pflicht"));

        String series = "Serie ohne Pflicht " + UUID.randomUUID();
        as(PARENT).formParam("title", series).formParam("assigneeId", userId(KID)).formParam("repeat", "DAILY")
                .formParam("primaryChoice", "1").formParam("date", LocalDate.now(ZONE).toString()).post("/tasks").then().statusCode(303);
        assertFalse(QuarkusTransaction.requiringNew().call(() -> TaskTemplate.<TaskTemplate>find("title", series).firstResult().primary));
    }

    @Test
    void parentsDescribeExtrasWithTextAndAnExamplePhoto() {
        String title = "Spuelmaschine " + UUID.randomUUID();
        as(PARENT).multiPart("title", title).multiPart("emoji", "🧽").multiPart("value", "8").multiPart("active", "true")
                .multiPart("description", "Alles im Schrank, Maschine zu").multiPart("needsPermission", "true")
                .multiPart("photo", "fertig.jpg", TestImages.jpeg(800, 600), "image/jpeg")
                .post("/chores/save").then().statusCode(303);
        Chore chore = QuarkusTransaction.requiringNew().call(() -> Chore.<Chore>find("title", title).firstResult());
        assertEquals("Alles im Schrank, Maschine zu", chore.description);
        assertTrue(chore.needsPermission);
        assertNotNull(chore.photoName);
        as(KID).get("/chores/" + chore.id + "/photo?thumb=true").then().statusCode(200).contentType("image/jpeg");
        as(KID).get("/chores").then().statusCode(200).body(containsString("/chores/" + chore.id + "/photo"))
                .body(containsString("Alles im Schrank"));

        as(PARENT).multiPart("id", String.valueOf(chore.id)).multiPart("title", title).multiPart("value", "8")
                .multiPart("active", "true").multiPart("removePhoto", "true").post("/chores/save").then().statusCode(303);
        assertNull(QuarkusTransaction.requiringNew().call(() -> Chore.<Chore>findById(chore.id).photoName));
        as(KID).get("/chores/" + chore.id + "/photo").then().statusCode(422);
    }

    @Test
    void newTaskFormOffersRecentTasks() {
        String title = "Geige üben " + UUID.randomUUID();
        task(PARENT, KID, title, null);
        task(PARENT, KID, title, null);
        String body = as(PARENT).get("/tasks/new").then().statusCode(200).extract().asString();
        assertTrue(body.contains("Wie vorher"));
        assertEquals(1, body.split(java.util.regex.Pattern.quote("data-title=\"" + title + "\"")).length - 1, "each title once");

        String kid = newKid("Vorher");
        String own = "Lego " + UUID.randomUUID();
        as(kid).formParam("title", own).formParam("date", LocalDate.now(ZONE).toString()).post("/tasks").then().statusCode(303);
        as(kid).get("/tasks/new").then().statusCode(200).body(containsString(own)).body(not(containsString(title)));
    }

    // ---------- helpers ----------

    static long chore(String title, boolean needsPermission, String description) {
        return QuarkusTransaction.requiringNew().call(() -> {
            Chore chore = new Chore();
            chore.title = title;
            chore.points = 6;
            chore.needsPermission = needsPermission;
            chore.description = description;
            chore.persist();
            return chore.id;
        });
    }

    static long task(String creator, String assignee, String title, Boolean primary) {
        return task(creator, assignee, title, primary, LocalDate.now(ZONE).toString());
    }

    static long task(String creator, String assignee, String title, Boolean primary, String date) {
        var request = as(creator).formParam("title", title).formParam("assigneeId", userId(assignee)).formParam("points", 5)
                .formParam("date", date);
        if (primary != null) {
            request = request.formParam("primaryChoice", "1");
            if (primary) {
                request = request.formParam("primary", "true");
            }
        }
        request.post("/tasks").then().statusCode(303);
        return QuarkusTransaction.requiringNew().call(() -> Task.<Task>find("title = ?1 order by id desc", title).firstResult().id);
    }

    static Task load(long id) {
        return QuarkusTransaction.requiringNew().call(() -> Task.<Task>findById(id));
    }

    static void advance(String kid, long taskId) {
        as(kid).header("Accept", "application/json").post("/tasks/" + taskId + "/advance").then().statusCode(200);
    }

    static Long requestOrNull(String kid) {
        return QuarkusTransaction.requiringNew().call(() -> {
            ChoreRequest r = ChoreRequest.<ChoreRequest>find("user.email", kid).firstResult();
            return r == null ? null : r.id;
        });
    }

    static long request(String kid) {
        Long id = requestOrNull(kid);
        assertNotNull(id, "request of " + kid);
        return id;
    }
}
