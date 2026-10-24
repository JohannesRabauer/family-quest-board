package de.rabauer.familyboard.service;

import java.time.LocalDate;
import java.util.List;

import de.rabauer.familyboard.FamilyConfig;
import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.RecurrenceRule;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskComment;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.model.TaskTemplate;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class TaskService {

    @Inject
    TimeService time;

    @Inject
    DayService days;

    @Inject
    PointsService points;

    @Inject
    FamilyConfig config;

    @Inject
    AttachmentService attachments;

    /**
     * Creates a task, or a recurring template when the form asks for one (parents only).
     *
     * @return the created task, or {@code null} when a recurring template was created
     */
    @Transactional
    public Task create(TaskForm form, AppUser me) {
        AppUser assignee = activeUser(form.assigneeId == null ? me.id : form.assigneeId);
        RecurrenceRule rule = me.isParent() ? form.rule() : null;
        if (rule != null) {
            createTemplate(form, rule, assignee, me);
            return null;
        }
        Task task = new Task();
        task.title = form.cleanTitle();
        task.description = form.cleanDescription();
        task.assignee = assignee;
        task.creator = me;
        task.date = form.parsedDate();
        task.originalDate = task.date;
        task.timeOfDay = form.parsedTime();
        task.durationMinutes = form.cleanDuration();
        task.points = pointsFor(form, me);
        task.emoji = form.cleanEmoji();
        task.status = TaskStatus.TODO;
        task.sortOrder = nextSortOrder(assignee, task.date);
        task.createdAt = time.instant();
        task.notified = isPastDue(task);
        task.persist();
        return task;
    }

    private void createTemplate(TaskForm form, RecurrenceRule rule, AppUser assignee, AppUser me) {
        TaskTemplate template = new TaskTemplate();
        template.title = form.cleanTitle();
        template.description = form.cleanDescription();
        template.assignee = assignee;
        template.creator = me;
        template.points = pointsFor(form, me);
        template.rule = rule;
        template.timeOfDay = form.parsedTime();
        template.durationMinutes = form.cleanDuration();
        template.emoji = form.cleanEmoji();
        LocalDate start = form.parsedDate();
        template.startDate = start == null || start.isBefore(time.today()) ? time.today() : start;
        template.endDate = form.parsedEndDate();
        if (rule == RecurrenceRule.WEEKDAYS) {
            int mask = 0;
            for (Integer day : form.days == null ? List.<Integer>of() : form.days) {
                if (day != null && day >= 1 && day <= 7) {
                    mask |= 1 << (day - 1);
                }
            }
            if (mask == 0) {
                throw new BusinessException("error_pick_weekday");
            }
            template.daysMask = mask;
        }
        if (rule == RecurrenceRule.MONTHLY) {
            int day = form.dayOfMonth == null ? template.startDate.getDayOfMonth() : form.dayOfMonth;
            if (day < 1 || day > 31) {
                throw new BusinessException("error_invalid_day_of_month");
            }
            template.dayOfMonth = day;
        }
        if (template.endDate != null && template.endDate.isBefore(template.startDate)) {
            throw new BusinessException("error_end_before_start");
        }
        template.persist();
        days.invalidate();
    }

    @Transactional
    public Task update(long id, TaskForm form, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canEdit(me, task));
        AppUser assignee = activeUser(form.assigneeId == null ? task.assignee.id : form.assigneeId);
        LocalDate newDate = form.parsedDate();
        if (!assignee.id.equals(task.assignee.id) || !java.util.Objects.equals(newDate, task.date)) {
            task.sortOrder = nextSortOrder(assignee, newDate);
            task.originalDate = newDate;
        }
        task.title = form.cleanTitle();
        task.description = form.cleanDescription();
        task.assignee = assignee;
        task.date = newDate;
        task.timeOfDay = form.parsedTime();
        Integer duration = form.cleanDuration();
        if (!java.util.Objects.equals(duration, task.durationMinutes)) {
            task.timerNotified = false;
        }
        task.durationMinutes = duration;
        task.emoji = form.cleanEmoji();
        if (me.isParent() && task.status != TaskStatus.APPROVED) {
            task.points = pointsFor(form, me);
        }
        task.notified = isPastDue(task);
        return task;
    }

    @Transactional
    public void delete(long id, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canEdit(me, task));
        attachments.deleteAllOf(task);
        TaskComment.delete("task", task);
        de.rabauer.familyboard.model.PointEntry.update("task = null where task = ?1", task);
        task.delete();
    }

    /**
     * Moves a task to a column and stores the new order of that column.
     *
     * @param order ids of the target column's cards, top to bottom (may be empty)
     */
    @Transactional
    public Task move(long id, TaskStatus status, List<Long> order, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canMove(me, task));
        if (status == TaskStatus.APPROVED) {
            throw new BusinessException("error_forbidden");
        }
        setStatus(task, status);
        int index = 0;
        for (Long cardId : order) {
            Task card = Task.findById(cardId);
            if (card != null && card.assignee.id.equals(task.assignee.id)
                    && java.util.Objects.equals(card.date, task.date)) {
                card.sortOrder = index++;
            }
        }
        return task;
    }

    /** One step to the right: To do, Doing, Done. */
    @Transactional
    public Task advance(long id, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canMove(me, task));
        setStatus(task, task.status == TaskStatus.TODO ? TaskStatus.DOING : TaskStatus.DONE);
        task.sortOrder = Integer.MAX_VALUE / 2;
        return task;
    }

    /** One step to the left: Done, Doing, To do (e.g. "not finished after all"). */
    @Transactional
    public Task back(long id, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canMove(me, task));
        if (task.status == TaskStatus.TODO) {
            return task;
        }
        setStatus(task, task.status == TaskStatus.DONE ? TaskStatus.DOING : TaskStatus.TODO);
        task.sortOrder = Integer.MAX_VALUE / 2;
        return task;
    }

    /**
     * From the task's detail page: one column forward ("start now", "finished") or back.
     * A repeated click is ignored, so a double tap cannot skip a column.
     */
    @Transactional
    public Task step(long id, TaskStatus target, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canMove(me, task));
        boolean allowed = (target == TaskStatus.DOING && task.status == TaskStatus.TODO)
                || (target == TaskStatus.DONE && task.status == TaskStatus.DOING)
                || (target == TaskStatus.TODO && task.status == TaskStatus.DOING)
                || (target == TaskStatus.DOING && task.status == TaskStatus.DONE);
        if (allowed) {
            setStatus(task, target);
            task.sortOrder = Integer.MAX_VALUE / 2;
        } else if (task.status != target) {
            throw new BusinessException("error_invalid_status");
        }
        return task;
    }

    /**
     * Starts or continues the timer. It has nothing to do with the task's column; a timer that ran
     * out starts again from the full length.
     */
    @Transactional
    public Task startTimer(long id, AppUser me) {
        Task task = timerTask(id, me);
        if (!task.isTimerRunning()) {
            if (task.remainingSeconds(time.instant()) == 0) {
                task.timerElapsedSeconds = 0;
            }
            task.startedAt = time.instant();
            task.timerNotified = false;
        }
        return task;
    }

    /** Stops the timer and keeps the time already used. */
    @Transactional
    public Task pauseTimer(long id, AppUser me) {
        Task task = timerTask(id, me);
        if (task.isTimerRunning()) {
            // At least one second, so a timer paused right after starting still counts as paused.
            long used = task.durationSeconds() - task.remainingSeconds(time.instant());
            task.timerElapsedSeconds = (int) Math.max(1, used);
            task.startedAt = null;
        }
        return task;
    }

    /** Back to the full length, stopped. The page asks before. */
    @Transactional
    public Task resetTimer(long id, AppUser me) {
        Task task = timerTask(id, me);
        task.startedAt = null;
        task.timerElapsedSeconds = 0;
        task.timerNotified = false;
        return task;
    }

    private Task timerTask(long id, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canMove(me, task));
        if (!task.hasDuration()) {
            throw new BusinessException("error_invalid_status");
        }
        return task;
    }

    private void setStatus(Task task, TaskStatus status) {
        if (status == TaskStatus.DONE && task.status != TaskStatus.DONE) {
            task.completedAt = time.instant();
        } else if (status != TaskStatus.DONE) {
            task.completedAt = null;
        }
        task.status = status;
    }

    @Transactional
    public Task approve(long id, AppUser parent) {
        Task task = find(id);
        Permissions.require(Permissions.canApprove(parent, task));
        task.status = TaskStatus.APPROVED;
        task.approvedBy = parent;
        points.creditTask(task, parent);
        return task;
    }

    /** Sends a "done" task back to Doing, e.g. when the room is not really clean yet. */
    @Transactional
    public Task reject(long id, AppUser parent) {
        Task task = find(id);
        Permissions.require(Permissions.canApprove(parent, task));
        task.status = TaskStatus.DOING;
        task.completedAt = null;
        return task;
    }

    /** Puts a task on a day's board, or back into the backlog when {@code date} is null. */
    @Transactional
    public Task plan(long id, LocalDate date, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canMove(me, task) || Permissions.canEdit(me, task));
        task.date = date;
        task.originalDate = date;
        task.sortOrder = nextSortOrder(task.assignee, date);
        task.notified = isPastDue(task);
        return task;
    }

    @Transactional
    public Task pickChore(long choreId, AppUser me) {
        Chore chore = Chore.findById(choreId);
        if (chore == null || !chore.active) {
            throw new BusinessException("error_not_found");
        }
        Task task = new Task();
        task.title = chore.title;
        task.emoji = chore.emoji;
        task.points = chore.points;
        task.durationMinutes = chore.durationMinutes;
        task.assignee = me;
        task.creator = me;
        task.date = time.today();
        task.originalDate = task.date;
        task.status = TaskStatus.TODO;
        task.sortOrder = nextSortOrder(me, task.date);
        task.createdAt = time.instant();
        task.persist();
        return task;
    }

    @Transactional
    public TaskComment comment(long taskId, String text, AppUser me) {
        String clean = TaskForm.blankToNull(text, 2000);
        if (clean == null) {
            throw new BusinessException("error_comment_empty");
        }
        TaskComment comment = new TaskComment();
        comment.task = find(taskId);
        comment.author = me;
        comment.text = clean;
        comment.createdAt = time.instant();
        comment.persist();
        return comment;
    }

    /** Stops a recurring task from today on and removes its untouched instances from today onwards. */
    @Transactional
    public void stopTemplate(long templateId) {
        TaskTemplate template = TaskTemplate.findById(templateId);
        if (template == null) {
            throw new BusinessException("error_not_found");
        }
        LocalDate today = time.today();
        template.endDate = today.minusDays(1);
        for (Task task : Task.<Task>list("template = ?1 and date >= ?2 and status = ?3", template, today, TaskStatus.TODO)) {
            attachments.deleteAllOf(task);
            TaskComment.delete("task", task);
            task.delete();
        }
        days.invalidate();
    }

    public Task find(long id) {
        Task task = Task.findById(id);
        if (task == null) {
            throw new BusinessException("error_not_found");
        }
        return task;
    }

    private int pointsFor(TaskForm form, AppUser me) {
        if (!me.isParent() || form.points == null) {
            return config.defaultPoints();
        }
        return Math.max(0, Math.min(form.points, 1000));
    }

    private boolean isPastDue(Task task) {
        return task.timeOfDay == null || task.date == null || task.date.isBefore(time.today())
                || (task.date.equals(time.today()) && !task.timeOfDay.isAfter(time.now()));
    }

    private static AppUser activeUser(long id) {
        AppUser user = AppUser.findById(id);
        if (user == null || !user.active) {
            throw new BusinessException("error_not_found");
        }
        return user;
    }

    private static int nextSortOrder(AppUser assignee, LocalDate date) {
        Integer max = date == null
                ? Task.find("select max(sortOrder) from Task where assignee = ?1 and date is null", assignee).project(Integer.class).firstResult()
                : Task.find("select max(sortOrder) from Task where assignee = ?1 and date = ?2", assignee, date).project(Integer.class).firstResult();
        return max == null ? 0 : Math.min(max, Integer.MAX_VALUE / 2) + 1;
    }
}
