package de.rabauer.familyboard;

import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.PARENT;
import static de.rabauer.familyboard.TestSupport.as;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import de.rabauer.familyboard.model.AppUser;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class PagesTest {

    @ParameterizedTest
    @ValueSource(strings = {"/board", "/family", "/chores", "/shop", "/points", "/me", "/tasks/new", "/board?date=2030-01-01"})
    void pagesRenderForKids(String path) {
        as(KID).get(path).then().statusCode(200).body(containsString("Familien-Quest"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/board", "/family", "/chores", "/shop", "/points", "/me", "/tasks/new", "/admin", "/approvals"})
    void pagesRenderForParents(String path) {
        as(PARENT).get(path).then().statusCode(200).body(containsString("Familien-Quest"));
    }

    @Test
    void germanIsTheDefaultLanguage() {
        as(KID).get("/board").then().statusCode(200)
                .body(containsString("Mein Tag"))
                .body(containsString("Zu tun"));
    }

    @Test
    void languageCanBeSwitchedToEnglish() {
        String email = TestSupport.KID2;
        try {
            as(email).formParam("lang", "en").post("/me/locale").then().statusCode(303);
            as(email).get("/board").then().statusCode(200)
                    .body(containsString("My day"))
                    .body(containsString("To do"))
                    .body(not(containsString("Zu tun")));
        } finally {
            QuarkusTransaction.requiringNew().run(() -> AppUser.findByEmail(email).orElseThrow().locale = "de");
        }
    }

    @Test
    void staticFilesArePublic() {
        io.restassured.RestAssured.given().get("/manifest.webmanifest").then().statusCode(200);
        io.restassured.RestAssured.given().get("/css/app.css").then().statusCode(200);
        io.restassured.RestAssured.given().get("/sw.js").then().statusCode(200);
        io.restassured.RestAssured.given().get("/q/health/ready").then().statusCode(200);
    }
}
