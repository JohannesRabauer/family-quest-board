package de.rabauer.familyboard.service;

import java.time.LocalTime;
import java.util.List;
import java.util.Locale;

import org.jboss.logging.Logger;

import de.rabauer.familyboard.FamilyConfig;
import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.RecurrenceRule;
import de.rabauer.familyboard.model.Role;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.model.TaskTemplate;
import de.rabauer.familyboard.security.UserDirectory;
import io.quarkus.runtime.StartupEvent;
import jakarta.annotation.Priority;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/** Seeds the allow-list from configuration (and demo data in dev mode) on startup. */
@ApplicationScoped
public class Bootstrap {

    private static final Logger LOG = Logger.getLogger(Bootstrap.class);
    static final List<String> COLORS = List.of("#ff6b6b", "#4dabf7", "#51cf66", "#fcc419", "#cc5de8", "#ff922b", "#20c997", "#f06595");

    @Inject
    FamilyConfig config;

    @Inject
    UserDirectory directory;

    @Inject
    TimeService time;

    void onStart(@Observes @Priority(10) StartupEvent event) {
        seed();
        directory.reload();
    }

    @Transactional
    void seed() {
        for (String entry : config.users().orElse(List.of())) {
            seedUser(entry);
        }
        if (config.demoData() && Task.count() == 0) {
            seedDemoTasks();
        }
        if (AppUser.count("role", Role.PARENT) == 0) {
            LOG.warn("No parent on the allow-list yet. Set FAMILY_USERS, e.g. FAMILY_USERS=you@gmail.com:PARENT:Mama");
        }
    }

    private void seedUser(String entry) {
        String[] parts = entry.trim().split(":", 3);
        if (parts.length < 2 || parts[0].isBlank()) {
            LOG.warnf("Ignoring invalid family.users entry '%s' (expected email:ROLE:Name)", entry);
            return;
        }
        String email = parts[0].trim().toLowerCase(Locale.ROOT);
        if (AppUser.findByEmail(email).isPresent()) {
            return;
        }
        AppUser user = new AppUser();
        user.email = email;
        user.role = Role.valueOf(parts[1].trim().toUpperCase(Locale.ROOT));
        user.displayName = parts.length > 2 && !parts[2].isBlank() ? parts[2].trim() : email.substring(0, email.indexOf('@') > 0 ? email.indexOf('@') : email.length());
        user.color = COLORS.get((int) (AppUser.count() % COLORS.size()));
        user.persist();
        LOG.infof("Added %s (%s) to the allow-list", user.email, user.role);
    }

    private void seedDemoTasks() {
        List<AppUser> kids = AppUser.list("role", Role.CHILD);
        AppUser parent = AppUser.find("role", Role.PARENT).firstResult();
        if (kids.isEmpty() || parent == null) {
            return;
        }
        int i = 0;
        for (AppUser kid : kids) {
            demoTask(kid, parent, "Mathe-Hausaufgaben", "📐", 10, TaskStatus.TODO, null, i++);
            demoTask(kid, parent, "Zähne putzen", "🪥", 2, TaskStatus.DONE, null, i++);
            demoTask(kid, kid, "Lego-Burg fertig bauen", "🏰", 5, TaskStatus.DOING, null, i++);
            TaskTemplate room = new TaskTemplate();
            room.title = "Zimmer aufräumen";
            room.emoji = "🧹";
            room.assignee = kid;
            room.creator = parent;
            room.points = 10;
            room.rule = RecurrenceRule.DAILY;
            room.timeOfDay = LocalTime.of(18, 0);
            room.startDate = time.today();
            room.persist();
        }
        demoTask(parent, parent, "Zahnarzttermin vereinbaren", "🦷", 0, TaskStatus.TODO, LocalTime.of(10, 0), i);
        LOG.info("Created demo tasks");
    }

    private void demoTask(AppUser assignee, AppUser creator, String title, String emoji, int points, TaskStatus status, LocalTime at, int order) {
        Task task = new Task();
        task.title = title;
        task.emoji = emoji;
        task.points = points;
        task.assignee = assignee;
        task.creator = creator;
        task.date = time.today();
        task.originalDate = task.date;
        task.timeOfDay = at;
        task.status = status;
        task.sortOrder = order;
        task.createdAt = time.instant();
        task.completedAt = status == TaskStatus.DONE ? time.instant() : null;
        task.notified = true;
        task.persist();
    }
}
