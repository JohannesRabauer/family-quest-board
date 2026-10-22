package de.rabauer.familyboard;

import static de.rabauer.familyboard.TestSupport.KID;
import static de.rabauer.familyboard.TestSupport.as;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;

import org.junit.jupiter.api.Test;

import io.quarkus.test.junit.QuarkusTest;

@QuarkusTest
class SecurityTest {

    @Test
    void anonymousUsersAreSentToLogin() {
        given().redirects().follow(false).get("/board").then()
                .statusCode(302)
                .header("Location", endsWith("/dev/login"));
    }

    @Test
    void emailsNotOnTheAllowListAreRejected() {
        as("stranger@example.com").get("/board").then()
                .statusCode(403)
                .body(containsString("Kein Zutritt"))
                .body(containsString("stranger@example.com"));
    }

    @Test
    void kidsCannotOpenAdminPages() {
        as(KID).get("/admin").then().statusCode(403);
        as(KID).get("/approvals").then().statusCode(403);
        as(KID).formParam("userId", 1).formParam("delta", 100).post("/points/adjust").then().statusCode(403);
    }

    @Test
    void logoutClearsTheSession() {
        given().redirects().follow(false).get("/logout").then()
                .statusCode(303)
                .header("Location", endsWith("/bye"));
        given().get("/bye").then().statusCode(200).body(containsString("Bis bald"));
    }
}
