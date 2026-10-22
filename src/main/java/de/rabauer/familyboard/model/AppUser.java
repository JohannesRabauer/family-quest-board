package de.rabauer.familyboard.model;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import io.quarkus.hibernate.orm.panache.PanacheEntityBase;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "app_user")
public class AppUser extends PanacheEntityBase {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    public String email;
    public String displayName;
    public String avatarUrl;

    @Enumerated(EnumType.STRING)
    public Role role;

    public String color;
    public String locale = "de";
    public boolean morningSummary = true;
    public boolean active = true;

    public boolean isParent() {
        return role == Role.PARENT;
    }

    public boolean isChild() {
        return role == Role.CHILD;
    }

    public Locale javaLocale() {
        return Locale.forLanguageTag(locale);
    }

    public String initial() {
        return displayName == null || displayName.isBlank() ? "?" : displayName.substring(0, 1).toUpperCase();
    }

    public static Optional<AppUser> findByEmail(String email) {
        return find("lower(email) = ?1", email.toLowerCase(Locale.ROOT)).firstResultOptional();
    }

    public static List<AppUser> listActive() {
        return list("active = true order by role desc, displayName");
    }

    public static List<AppUser> listAllSorted() {
        return list("order by active desc, role desc, displayName");
    }
}
