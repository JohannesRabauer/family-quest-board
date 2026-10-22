package de.rabauer.familyboard.service;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/**
 * A streak is the number of days in a row on which every task on the user's board got done.
 * Today counts once it is complete; an unfinished today does not break the streak yet.
 */
@ApplicationScoped
public class StreakService {

    private static final int MAX_DAYS = 365;

    @Inject
    TimeService time;

    public int streak(AppUser user) {
        LocalDate today = time.today();
        LocalDate from = today.minusDays(MAX_DAYS);
        List<Object[]> rows = Task.find("select date, status from Task where assignee = ?1 and date between ?2 and ?3",
                user, from, today).project(Object[].class).list();
        Set<LocalDate> withTasks = new HashSet<>();
        Set<LocalDate> incomplete = new HashSet<>();
        for (Object[] row : rows) {
            LocalDate date = (LocalDate) row[0];
            withTasks.add(date);
            if (!((TaskStatus) row[1]).isFinished()) {
                incomplete.add(date);
            }
        }
        int streak = 0;
        LocalDate day = today;
        if (!withTasks.contains(day) || incomplete.contains(day)) {
            day = day.minusDays(1);
        }
        while (!day.isBefore(from) && withTasks.contains(day) && !incomplete.contains(day)) {
            streak++;
            day = day.minusDays(1);
        }
        return streak;
    }
}
