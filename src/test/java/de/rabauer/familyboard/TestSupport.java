package de.rabauer.familyboard;

import static io.restassured.RestAssured.given;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.security.DevAuthMechanism;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.restassured.specification.RequestSpecification;

/** Users from the test profile's allow-list and a request builder that logs in as one of them. */
public final class TestSupport {

    public static final String PARENT = "parent@example.com";
    public static final String KID = "kid@example.com";
    public static final String KID2 = "kid2@example.com";

    private TestSupport() {
    }

    public static RequestSpecification as(String email) {
        return given().header(DevAuthMechanism.HEADER, email).redirects().follow(false);
    }

    /**
     * A new child with an empty board (the shared test kids collect open duties from other tests,
     * which would keep extras locked).
     */
    public static String newKid(String name) {
        String email = name.toLowerCase(java.util.Locale.ROOT) + "-" + java.util.UUID.randomUUID() + "@example.com";
        as(PARENT).formParam("email", email).formParam("displayName", name).formParam("role", "CHILD")
                .formParam("color", "#4dabf7").post("/admin/users").then().statusCode(303);
        return email;
    }

    public static long userId(String email) {
        return QuarkusTransaction.requiringNew().call(() -> AppUser.findByEmail(email).orElseThrow().id);
    }
}
