package de.rabauer.familyboard.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import de.rabauer.familyboard.FamilyConfig;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** The family's notion of "today" and "now". The clock can be replaced in tests. */
@ApplicationScoped
public class TimeService {

    /** Static copy for template extensions, which cannot inject beans. */
    static volatile ZoneId zone = ZoneId.of("Europe/Berlin");

    private Clock clock;

    TimeService() {
    }

    @Inject
    public TimeService(FamilyConfig config) {
        zone = config.zone();
        this.clock = Clock.system(config.zone());
    }

    public static ZoneId zone() {
        return zone;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    public LocalTime now() {
        return LocalTime.now(clock);
    }

    public Instant instant() {
        return clock.instant();
    }

    public void setClock(Clock clock) {
        this.clock = clock;
    }
}
