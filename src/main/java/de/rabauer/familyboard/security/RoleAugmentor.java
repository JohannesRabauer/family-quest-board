package de.rabauer.familyboard.security;

import java.security.Principal;

import org.eclipse.microprofile.jwt.JsonWebToken;

import io.quarkus.security.identity.AuthenticationRequestContext;
import io.quarkus.security.identity.SecurityIdentity;
import io.quarkus.security.identity.SecurityIdentityAugmentor;
import io.quarkus.security.runtime.QuarkusSecurityIdentity;
import io.smallrye.mutiny.Uni;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** Grants PARENT or CHILD to logins whose email is on the allow-list; everyone else gets no role. */
@ApplicationScoped
public class RoleAugmentor implements SecurityIdentityAugmentor {

    @Inject
    UserDirectory directory;

    @Override
    public Uni<SecurityIdentity> augment(SecurityIdentity identity, AuthenticationRequestContext context) {
        if (identity.isAnonymous()) {
            return Uni.createFrom().item(identity);
        }
        String email = emailOf(identity.getPrincipal());
        return Uni.createFrom().item(directory.roleOf(email)
                .<SecurityIdentity>map(role -> QuarkusSecurityIdentity.builder(identity).addRole(role.name()).build())
                .orElse(identity));
    }

    /** The login email, or {@code null} when Google says it is not verified. */
    public static String emailOf(Principal principal) {
        if (principal instanceof JsonWebToken jwt) {
            Object verified = jwt.getClaim("email_verified");
            if (verified != null && !Boolean.parseBoolean(verified.toString())) {
                return null;
            }
            String email = jwt.getClaim("email");
            return email != null ? email : jwt.getName();
        }
        return principal.getName();
    }
}
