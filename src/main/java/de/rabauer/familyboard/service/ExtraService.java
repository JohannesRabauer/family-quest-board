package de.rabauer.familyboard.service;

import java.util.List;

import de.rabauer.familyboard.i18n.AppMessages;
import de.rabauer.familyboard.i18n.Messages;
import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.ChoreRequest;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.push.PushService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

/**
 * Extras from the catalog. Kids get one only when all of today's duties are approved, one at a
 * time, and for extras that need permission only after a parent said yes.
 */
@ApplicationScoped
public class ExtraService {

    @Inject
    TimeService time;

    @Inject
    TaskService tasks;

    @Inject
    PushService push;

    /** What still stands between a kid and the next extra; {@link #open()} when nothing does. */
    public record Gate(List<Task> openDuties, Task openExtra, ChoreRequest waiting) {

        public boolean open() {
            return openDuties.isEmpty() && openExtra == null && waiting == null;
        }
    }

    public Gate gate(AppUser kid) {
        List<Task> duties = Task.list("assignee = ?1 and date = ?2 and primary = true and status <> ?3 order by sortOrder, id",
                kid, time.today(), TaskStatus.APPROVED);
        Task extra = Task.find("assignee = ?1 and chore is not null and status <> ?2 and (date is null or date <= ?3) order by createdAt",
                kid, TaskStatus.APPROVED, time.today()).firstResult();
        ChoreRequest waiting = ChoreRequest.find("user", kid).firstResult();
        return new Gate(duties, extra, waiting);
    }

    /** Takes an extra that needs no permission. Parents may hand out any extra at any time. */
    @Transactional
    public Task pick(long choreId, AppUser me) {
        Chore chore = activeChore(choreId);
        if (me.isChild()) {
            if (chore.needsPermission) {
                throw new BusinessException("error_extra_ask_first");
            }
            requireOpen(gate(me));
        }
        return tasks.createFromChore(chore, me, me);
    }

    /** A kid asks for an extra that needs permission; parents see it under "Freigaben". */
    @Transactional
    public ChoreRequest ask(long choreId, AppUser kid) {
        Chore chore = activeChore(choreId);
        Permissions.require(kid.isChild() && chore.needsPermission);
        requireOpen(gate(kid));
        ChoreRequest request = new ChoreRequest();
        request.chore = chore;
        request.user = kid;
        request.createdAt = time.instant();
        request.persist();
        return request;
    }

    /** Tells the parents about a new request (outside the transaction: push needs the network). */
    public void notifyParents(AppUser kid, String choreTitle) {
        for (AppUser parent : io.quarkus.narayana.jta.QuarkusTransaction.requiringNew().call(AppUser::listActive)) {
            if (parent.isParent()) {
                AppMessages msg = Messages.of(parent.locale);
                push.send(parent, "🙋 " + msg.extra_request_push_title(kid.displayName), choreTitle, "/approvals");
            }
        }
    }

    /** A parent says yes: the extra lands on the kid's board for today. */
    @Transactional
    public Task allow(long requestId, AppUser parent) {
        Permissions.require(parent.isParent());
        ChoreRequest request = request(requestId);
        Task task = tasks.createFromChore(request.chore, request.user, parent);
        request.delete();
        return task;
    }

    @Transactional
    public void decline(long requestId, AppUser parent) {
        Permissions.require(parent.isParent());
        request(requestId).delete();
    }

    private static void requireOpen(Gate gate) {
        if (!gate.openDuties().isEmpty()) {
            throw new BusinessException("error_extra_duties_open");
        }
        if (gate.openExtra() != null) {
            throw new BusinessException("error_extra_one_at_a_time");
        }
        if (gate.waiting() != null) {
            throw new BusinessException("error_extra_waiting");
        }
    }

    private static Chore activeChore(long id) {
        Chore chore = Chore.findById(id);
        if (chore == null || !chore.active) {
            throw new BusinessException("error_not_found");
        }
        return chore;
    }

    private static ChoreRequest request(long id) {
        ChoreRequest request = ChoreRequest.findById(id);
        if (request == null) {
            throw new BusinessException("error_not_found");
        }
        return request;
    }
}
