package de.rabauer.familyboard.security;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Role;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

/**
 * In-memory copy of the allow-list (active users and their roles), so the security layer can map
 * a login to a role without touching the database on the I/O thread.
 */
@ApplicationScoped
public class UserDirectory {

    private volatile Map<String, Role> roles = Map.of();

    @Transactional
    public void reload() {
        Map<String, Role> fresh = new ConcurrentHashMap<>();
        for (AppUser user : AppUser.listActive()) {
            fresh.put(normalize(user.email), user.role);
        }
        roles = fresh;
    }

    public Optional<Role> roleOf(String email) {
        return email == null ? Optional.empty() : Optional.ofNullable(roles.get(normalize(email)));
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
