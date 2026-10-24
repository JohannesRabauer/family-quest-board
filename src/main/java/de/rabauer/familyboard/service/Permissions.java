package de.rabauer.familyboard.service;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskStatus;

/**
 * Who may do what with a task. Kids work only on their own tasks: move them, run the timer, comment
 * and add photos. They may create tasks for themselves (without points), but not change them later.
 */
public final class Permissions {

    private Permissions() {
    }

    public static boolean canMove(AppUser me, Task task) {
        return task.status != TaskStatus.APPROVED && (me.isParent() || task.assignee.id.equals(me.id));
    }

    /** Title, points, date and so on, and deleting: parents only. Kids just work on their tasks. */
    public static boolean canEdit(AppUser me, Task task) {
        return me.isParent();
    }

    /** Comments and photos: parents, and kids on their own tasks. */
    public static boolean canContribute(AppUser me, Task task) {
        return me.isParent() || task.assignee.id.equals(me.id);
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
