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
    void crossSiteFormPostsAreBlocked() {
        // Another site (even a sibling subdomain) cannot post forms with the family's session.
        as(KID).header("Origin", "https://www.rabauer.dev").formParam("lang", "en").post("/me/locale").then().statusCode(403);
        as(KID).header("Origin", "null").formParam("lang", "en").post("/me/locale").then().statusCode(403);
        as(KID).header("Referer", "https://evil.example/page").formParam("lang", "en").post("/me/locale").then().statusCode(403);
        // The app's own pages still work.
        as(KID).header("Origin", "http://localhost:8081").formParam("lang", "de").post("/me/locale").then().statusCode(303);
        as(KID).header("Referer", "http://localhost:8081/me").formParam("lang", "de").post("/me/locale").then().statusCode(303);
    }

    @Test
    void securityHeadersAreSet() {
        given().get("/bye").then().statusCode(200)
                .header("Content-Security-Policy", containsString("script-src 'self';"))
                .header("Content-Security-Policy", containsString("frame-ancestors 'none'"))
                .header("X-Frame-Options", "DENY")
                .header("X-Content-Type-Options", "nosniff")
                .header("Referrer-Policy", "same-origin")
                .header("Strict-Transport-Security", containsString("max-age="));
    }

    @Test
    void logoutClearsTheSession() {
        given().redirects().follow(false).get("/logout").then()
                .statusCode(303)
                .header("Location", endsWith("/bye"));
        given().get("/bye").then().statusCode(200).body(containsString("Bis bald"));
    }
}
