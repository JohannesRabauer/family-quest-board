package de.rabauer.familyboard.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.stream.Stream;

import javax.sql.DataSource;

import org.jboss.logging.Logger;

import de.rabauer.familyboard.FamilyConfig;
import io.quarkus.scheduler.Scheduled;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** Nightly online backup of the H2 database into a zip file; keeps the newest N copies. */
@ApplicationScoped
public class BackupJob {

    private static final Logger LOG = Logger.getLogger(BackupJob.class);

    @Inject
    DataSource dataSource;

    @Inject
    FamilyConfig config;

    @Inject
    TimeService time;

    @Scheduled(cron = "${family.backup.cron:0 30 2 * * ?}", identity = "backup")
    void nightly() {
        try {
            backup();
        } catch (Exception e) {
            LOG.error("Backup failed", e);
        }
    }

    public Path backup() throws IOException, SQLException {
        Path dir = Path.of(config.backup().dir()).toAbsolutePath();
        Files.createDirectories(dir);
        Path target = dir.resolve("family-" + time.today() + ".zip");
        Files.deleteIfExists(target);
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("BACKUP TO '" + target.toString().replace("'", "''") + "'");
        }
        prune(dir);
        int photos = copyPhotos(dir.resolve("uploads"));
        LOG.infof("Database backed up to %s, %d new photo file(s) copied", target, photos);
        return target;
    }

    /** Photos never change, so only files missing in the backup are copied (and none are removed). */
    int copyPhotos(Path target) throws IOException {
        Path source = Path.of(config.uploadsDir()).toAbsolutePath();
        if (!Files.isDirectory(source)) {
            return 0;
        }
        Files.createDirectories(target);
        int copied = 0;
        try (Stream<Path> files = Files.list(source)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                Path copy = target.resolve(file.getFileName());
                if (!Files.exists(copy)) {
                    Files.copy(file, copy);
                    copied++;
                }
            }
        }
        return copied;
    }

    private void prune(Path dir) throws IOException {
        List<Path> backups;
        try (Stream<Path> files = Files.list(dir)) {
            backups = files.filter(p -> p.getFileName().toString().matches("family-\\d{4}-\\d{2}-\\d{2}\\.zip"))
                    .sorted()
                    .toList();
        }
        for (int i = 0; i < backups.size() - config.backup().keep(); i++) {
            Files.deleteIfExists(backups.get(i));
        }
    }
}
