package de.rabauer.familyboard.service;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;

/** Who may do what with a task (see the roles table in SPEC.md). */
public final class Permissions {

    private Permissions() {
    }

    public static boolean canMove(AppUser me, Task task) {
        return task.status != TaskStatus.APPROVED && (me.isParent() || task.assignee.id.equals(me.id));
    }

    public static boolean canEdit(AppUser me, Task task) {
        return me.isParent() || (task.creator.id.equals(me.id) && task.status != TaskStatus.APPROVED);
    }

    public static boolean canApprove(AppUser me, Task task) {
        return me.isParent() && task.isAwaitingApproval();
    }

    public static void require(boolean allowed) {
        if (!allowed) {
            throw new BusinessException("error_forbidden");
        }
    }
}
