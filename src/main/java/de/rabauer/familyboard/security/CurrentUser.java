package de.rabauer.familyboard.security;

import java.util.Objects;

import org.eclipse.microprofile.jwt.JsonWebToken;

import de.rabauer.familyboard.model.AppUser;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.quarkus.security.ForbiddenException;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;

/** The logged-in family member for the current request. */
@RequestScoped
public class CurrentUser {

    @Inject
    SecurityIdentity identity;

    private Long userId;

    public AppUser get() {
        if (userId != null) {
            return AppUser.findById(userId);
        }
        String email = RoleAugmentor.emailOf(identity.getPrincipal());
        AppUser user = email == null ? null : AppUser.findByEmail(email).filter(u -> u.active).orElse(null);
        if (user == null) {
            throw new ForbiddenException();
        }
        userId = user.id;
        syncGoogleProfile(user);
        return user;
    }

    public boolean isParent() {
        return identity.hasRole(Roles.PARENT);
    }

    /** Takes over the Google profile picture (and a name, if none was set) on login. */
    private void syncGoogleProfile(AppUser user) {
        if (!(identity.getPrincipal() instanceof JsonWebToken jwt)) {
            return;
        }
        String picture = jwt.getClaim("picture");
        String name = jwt.getClaim("given_name");
        boolean newPicture = picture != null && !Objects.equals(picture, user.avatarUrl);
        boolean newName = name != null && (user.displayName == null || user.displayName.isBlank());
        if (newPicture || newName) {
            Long id = user.id;
            QuarkusTransaction.requiringNew().run(() -> {
                AppUser fresh = AppUser.findById(id);
                if (newPicture) {
                    fresh.avatarUrl = picture;
                }
                if (newName) {
                    fresh.displayName = name;
                }
            });
            if (newPicture) {
                user.avatarUrl = picture;
            }
            if (newName) {
                user.displayName = name;
            }
        }
    }
}
