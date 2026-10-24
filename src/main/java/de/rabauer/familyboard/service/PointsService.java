package de.rabauer.familyboard.service;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.PointEntry;
import de.rabauer.familyboard.model.PointReason;
import de.rabauer.familyboard.model.Reward;
import de.rabauer.familyboard.model.Task;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/** The points ledger: earning, redeeming and manual adjustments. */
@ApplicationScoped
public class PointsService {

    @Inject
    TimeService time;

    /**
     * Points the user can spend today: today's confirmed entries minus today's redemptions still
     * waiting for a parent. Every day starts at zero; points do not carry over.
     */
    public int available(AppUser user) {
        Long sum = PointEntry.find("select coalesce(sum(delta), 0) from PointEntry where user = ?1 and validOn = ?2 and (confirmed = true or delta < 0)",
                user, time.today()).project(Long.class).firstResult();
        return sum == null ? 0 : sum.intValue();
    }

    @Transactional
    public void creditTask(Task task, AppUser approver) {
        if (task.points == 0) {
            return;
        }
        PointEntry entry = entry(task.assignee, task.points, PointReason.TASK, approver);
        entry.task = task;
        entry.note = task.title;
        entry.persist();
    }

    /** Reserves the cost right away; a parent then confirms (keeps) or declines (refunds) it. */
    @Transactional
    public PointEntry redeem(AppUser user, Reward reward) {
        if (!reward.active) {
            throw new BusinessException("error_reward_inactive");
        }
        if (available(user) < reward.cost) {
            throw new BusinessException("error_not_enough_points");
        }
        PointEntry entry = entry(user, -reward.cost, PointReason.REDEEM, user);
        entry.reward = reward;
        entry.note = reward.title;
        entry.confirmed = false;
        entry.persist();
        return entry;
    }

    @Transactional
    public void confirmRedemption(long entryId) {
        PointEntry entry = pendingRedemption(entryId);
        entry.confirmed = true;
    }

    @Transactional
    public void declineRedemption(long entryId) {
        pendingRedemption(entryId).delete();
    }

    @Transactional
    public void adjust(AppUser user, int delta, String note, AppUser parent) {
        if (delta == 0) {
            throw new BusinessException("error_points_zero");
        }
        PointEntry entry = entry(user, delta, delta > 0 ? PointReason.BONUS : PointReason.PENALTY, parent);
        entry.note = note;
        entry.persist();
    }

    private PointEntry pendingRedemption(long entryId) {
        PointEntry entry = PointEntry.findById(entryId);
        if (entry == null || entry.reason != PointReason.REDEEM || entry.confirmed) {
            throw new BusinessException("error_not_found");
        }
        return entry;
    }

    private PointEntry entry(AppUser user, int delta, PointReason reason, AppUser createdBy) {
        PointEntry entry = new PointEntry();
        entry.user = user;
        entry.delta = delta;
        entry.reason = reason;
        entry.createdBy = createdBy;
        entry.createdAt = time.instant();
        entry.validOn = time.today();
        entry.confirmed = true;
        return entry;
    }
}
