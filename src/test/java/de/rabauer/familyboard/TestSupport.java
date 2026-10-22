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

    public static long userId(String email) {
        return QuarkusTransaction.requiringNew().call(() -> AppUser.findByEmail(email).orElseThrow().id);
    }
}
