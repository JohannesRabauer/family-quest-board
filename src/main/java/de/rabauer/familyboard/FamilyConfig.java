package de.rabauer.familyboard;

import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import io.smallrye.config.ConfigMapping;
import io.smallrye.config.WithDefault;

@ConfigMapping(prefix = "family")
public interface FamilyConfig {

    /** Time zone that defines "today" for all boards. */
    @WithDefault("Europe/Berlin")
    ZoneId zone();

    /** Points a parent's task gets when the form leaves them out; kids' own tasks start at 0. */
    @WithDefault("5")
    int defaultPoints();

    /**
     * Allow-list seeded on startup, one entry per user: {@code email:ROLE:Display name}, e.g.
     * {@code mama@gmail.com:PARENT:Mama}. Parents can add more users in the app.
     */
    Optional<List<String>> users();

    /** Fill an empty database with demo users and tasks (dev mode). */
    @WithDefault("false")
    boolean demoData();

    /** Folder for task photos; next to the database, so it is part of the data volume. */
    @WithDefault("data/uploads")
    String uploadsDir();

    Backup backup();

    Push push();

    interface Backup {
        @WithDefault("backups")
        String dir();

        @WithDefault("14")
        int keep();

        /** When the nightly backup runs. */
        @WithDefault("0 30 2 * * ?")
        String cron();
    }

    interface Push {
        /** Contact for push services, sent in the VAPID token. */
        @WithDefault("mailto:admin@example.com")
        String subject();

        /** Base64url VAPID public key; generated and stored in the database when empty. */
        Optional<String> publicKey();

        /** Base64url VAPID private key; generated and stored in the database when empty. */
        Optional<String> privateKey();

        /** When the morning summary is sent (Quartz cron, family time zone). */
        @WithDefault("0 0 7 * * ?")
        String morningCron();
    }
}
