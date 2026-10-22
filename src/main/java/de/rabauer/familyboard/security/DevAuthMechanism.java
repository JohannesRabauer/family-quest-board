package de.rabauer.familyboard.security;

import java.util.Optional;
import java.util.Set;

import io.quarkus.arc.profile.IfBuildProfile;
import io.quarkus.security.identity.IdentityProviderManager;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.request.AuthenticationRequest;
import io.quarkus.security.identity.request.TrustedAuthenticationRequest;
import io.quarkus.vertx.http.runtime.security.ChallengeData;
import io.quarkus.vertx.http.runtime.security.HttpAuthenticationMechanism;
import io.smallrye.mutiny.Uni;
import io.vertx.core.http.Cookie;
import io.vertx.ext.web.RoutingContext;
import jakarta.enterprise.context.ApplicationScoped;

/**
 * Fake login for dev mode and tests: the user is taken from the {@code fqb-dev-user} cookie (set by
 * {@code /dev/login}) or the {@code X-Dev-User} header. Not part of production builds.
 */
@ApplicationScoped
@IfBuildProfile(anyOf = {"dev", "test"})
public class DevAuthMechanism implements HttpAuthenticationMechanism {

    public static final String COOKIE = "fqb-dev-user";
    public static final String HEADER = "X-Dev-User";

    @Override
    public Uni<SecurityIdentity> authenticate(RoutingContext context, IdentityProviderManager identityProviderManager) {
        String email = context.request().getHeader(HEADER);
        if (email == null) {
            Cookie cookie = context.request().getCookie(COOKIE);
            email = cookie == null ? null : cookie.getValue();
        }
        if (email == null || email.isBlank()) {
            return Uni.createFrom().optional(Optional.empty());
        }
        return identityProviderManager.authenticate(new TrustedAuthenticationRequest(email));
    }

    @Override
    public Uni<ChallengeData> getChallenge(RoutingContext context) {
        return Uni.createFrom().item(new ChallengeData(302, "Location", "/dev/login"));
    }

    @Override
    public Set<Class<? extends AuthenticationRequest>> getCredentialTypes() {
        return Set.of(TrustedAuthenticationRequest.class);
    }
}
