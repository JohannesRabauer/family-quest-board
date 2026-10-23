package de.rabauer.familyboard;

import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.as;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.UUID;

import org.junit.jupiter.api.Test;

import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.Reward;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class CatalogTest {

    private static final String FORM_UTF8 = "application/x-www-form-urlencoded; charset=UTF-8";

    @Test
    void parentCreatesEditsAndDeletesAChore() {
        String title = "Wash the car " + UUID.randomUUID();
        as(PARENT).get("/chores/new").then().statusCode(200).body(containsString("data-catalog-form"));
        as(PARENT).contentType(FORM_UTF8).formParam("title", title).formParam("emoji", "🚗").formParam("value", 25).formParam("active", "true")
                .post("/chores/save").then().statusCode(303);
        Chore chore = QuarkusTransaction.requiringNew().call(() -> Chore.<Chore>find("title", title).firstResult());
        assertEquals(25, chore.points);
        assertEquals("🚗", chore.emoji);

        as(PARENT).get("/chores/" + chore.id + "/edit").then().statusCode(200).body(containsString(title));
        as(PARENT).contentType(FORM_UTF8).formParam("id", chore.id).formParam("title", title).formParam("emoji", "🦄").formParam("value", 40)
                .post("/chores/save").then().statusCode(303);
        Chore edited = QuarkusTransaction.requiringNew().call(() -> Chore.<Chore>findById(chore.id));
        assertEquals(40, edited.points);
        assertEquals("🦄", edited.emoji);
        assertFalse(edited.active, "unticked checkbox hides the chore");

        // Hidden chores are not offered to kids, but parents still see them.
        as(KID).get("/chores").then().statusCode(200).body(not(containsString(title)));
        as(PARENT).get("/chores").then().statusCode(200).body(containsString(title));

        as(PARENT).post("/chores/" + chore.id + "/delete").then().statusCode(303);
        assertNull(QuarkusTransaction.requiringNew().call(() -> Chore.findById(chore.id)));
    }

    @Test
    void parentCreatesAReward() {
        String title = "Cinema " + UUID.randomUUID();
        as(PARENT).contentType(FORM_UTF8).formParam("title", title).formParam("emoji", "🎬").formParam("value", 60).formParam("active", "true")
                .post("/shop/save").then().statusCode(303);
        Reward reward = QuarkusTransaction.requiringNew().call(() -> Reward.<Reward>find("title", title).firstResult());
        assertEquals(60, reward.cost);
        as(KID).get("/shop").then().statusCode(200).body(containsString(title)).body(not(containsString("/shop/new")));
        as(PARENT).get("/shop").then().statusCode(200).body(containsString("/shop/" + reward.id + "/edit"));
    }

    @Test
    void kidsCannotEditTheCatalog() {
        as(KID).get("/chores/new").then().statusCode(403);
        as(KID).get("/shop/new").then().statusCode(403);
        as(KID).formParam("title", "Free candy").formParam("value", 0).post("/shop/save").then().statusCode(403);
    }
}
