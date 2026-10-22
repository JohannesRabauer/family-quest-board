package de.rabauer.familyboard.web;

import java.util.Locale;

import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.RestPath;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.Reward;
import de.rabauer.familyboard.model.Role;
import de.rabauer.familyboard.model.TaskTemplate;
import de.rabauer.familyboard.security.Roles;
import de.rabauer.familyboard.security.UserDirectory;
import de.rabauer.familyboard.service.BusinessException;
import de.rabauer.familyboard.service.TaskService;
import de.rabauer.familyboard.service.TimeService;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;

/** Parents' settings: family members (the allow-list), chore catalog, reward shop, recurring tasks. */
@Path("/admin")
@RolesAllowed(Roles.PARENT)
public class AdminResource {

    @Inject
    Template admin;

    @Inject
    Views views;

    @Inject
    UserDirectory directory;

    @Inject
    TaskService tasks;

    @Inject
    TimeService time;

    @GET
    public TemplateInstance admin() {
        return views.page(admin, "admin")
                .data("users", AppUser.listAllSorted())
                .data("chores", Chore.listAllSorted())
                .data("rewards", Reward.listAllSorted())
                .data("templates", TaskTemplate.listCurrent(time.today()));
    }

    @POST
    @Path("users")
    @Transactional
    public Response addUser(@RestForm String email, @RestForm String displayName, @RestForm String role, @RestForm String color) {
        String clean = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        if (!clean.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new BusinessException("error_invalid_email");
        }
        if (AppUser.findByEmail(clean).isPresent()) {
            throw new BusinessException("error_email_exists");
        }
        AppUser user = new AppUser();
        user.email = clean;
        user.displayName = required(displayName, 100);
        user.role = parseRole(role);
        user.color = color(color);
        user.persist();
        directory.reload();
        return Views.redirect("/admin#users");
    }

    @POST
    @Path("users/{id}")
    @Transactional
    public Response updateUser(@RestPath long id, @RestForm String displayName, @RestForm String role,
            @RestForm String color, @RestForm boolean active) {
        AppUser user = AppUser.findById(id);
        if (user == null) {
            throw new BusinessException("error_not_found");
        }
        Role newRole = parseRole(role);
        if (user.id.equals(views.me().id) && (!active || newRole != Role.PARENT)) {
            throw new BusinessException("error_cannot_demote_self");
        }
        user.displayName = required(displayName, 100);
        user.role = newRole;
        user.color = color(color);
        user.active = active;
        directory.reload();
        return Views.redirect("/admin#users");
    }

    @POST
    @Path("chores")
    @Transactional
    public Response addChore(@RestForm String title, @RestForm String emoji, @RestForm int points) {
        Chore chore = new Chore();
        chore.title = required(title, 200);
        chore.emoji = optional(emoji);
        chore.points = Math.max(0, points);
        chore.persist();
        return Views.redirect("/admin#chores");
    }

    @POST
    @Path("chores/{id}")
    @Transactional
    public Response updateChore(@RestPath long id, @RestForm String title, @RestForm String emoji,
            @RestForm int points, @RestForm boolean active) {
        Chore chore = Chore.findById(id);
        if (chore == null) {
            throw new BusinessException("error_not_found");
        }
        chore.title = required(title, 200);
        chore.emoji = optional(emoji);
        chore.points = Math.max(0, points);
        chore.active = active;
        return Views.redirect("/admin#chores");
    }

    @POST
    @Path("rewards")
    @Transactional
    public Response addReward(@RestForm String title, @RestForm String emoji, @RestForm int cost) {
        Reward reward = new Reward();
        reward.title = required(title, 200);
        reward.emoji = optional(emoji);
        reward.cost = Math.max(1, cost);
        reward.persist();
        return Views.redirect("/admin#rewards");
    }

    @POST
    @Path("rewards/{id}")
    @Transactional
    public Response updateReward(@RestPath long id, @RestForm String title, @RestForm String emoji,
            @RestForm int cost, @RestForm boolean active) {
        Reward reward = Reward.findById(id);
        if (reward == null) {
            throw new BusinessException("error_not_found");
        }
        reward.title = required(title, 200);
        reward.emoji = optional(emoji);
        reward.cost = Math.max(1, cost);
        reward.active = active;
        return Views.redirect("/admin#rewards");
    }

    @POST
    @Path("recurring/{id}/stop")
    public Response stopRecurring(@RestPath long id) {
        tasks.stopTemplate(id);
        return Views.redirect("/admin#recurring");
    }

    private static Role parseRole(String role) {
        try {
            return Role.valueOf(role);
        } catch (RuntimeException e) {
            throw new BusinessException("error_invalid_role");
        }
    }

    private static String color(String color) {
        return color != null && color.matches("#[0-9a-fA-F]{6}") ? color : "#4dabf7";
    }

    private static String required(String value, int max) {
        if (value == null || value.isBlank()) {
            throw new BusinessException("error_title_required");
        }
        String v = value.strip();
        return v.length() > max ? v.substring(0, max) : v;
    }

    private static String optional(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
