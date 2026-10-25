package de.rabauer.familyboard.service;

import java.time.LocalDate;
import java.util.List;

import de.rabauer.familyboard.FamilyConfig;
import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.RecurrenceRule;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskComment;
import de.rabauer.familyboard.model.TaskEvent;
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

    @Inject
    HistoryService history;

    /**
     * Creates a task, or a recurring template when the form asks for one (parents only).
     *
     * @return the created task, or {@code null} when a recurring template was created
     */
    @Transactional
    public Task create(TaskForm form, AppUser me) {
        // Kids only ever create tasks for themselves.
        AppUser assignee = activeUser(form.assigneeId == null || me.isChild() ? me.id : form.assigneeId);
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
        task.primary = form.primaryFor(me.isParent());
        task.emoji = form.cleanEmoji();
        task.status = TaskStatus.TODO;
        task.sortOrder = nextSortOrder(assignee, task.date);
        task.createdAt = time.instant();
        task.notified = isPastDue(task);
        task.persist();
        history.record(task, me, TaskEvent.Type.CREATED);
        return task;
    }

    private void createTemplate(TaskForm form, RecurrenceRule rule, AppUser assignee, AppUser me) {
        TaskTemplate template = new TaskTemplate();
        template.creator = me;
        LocalDate start = form.parsedDate();
        template.startDate = start == null || start.isBefore(time.today()) ? time.today() : start;
        applyTemplate(template, form, rule, assignee, me);
        template.persist();
        days.invalidate();
    }

    /**
     * Edits a recurring task (parents). Its upcoming instances that were not started yet follow the
     * change; instances on days that no longer match are removed, new matching days get one.
     */
    @Transactional
    public TaskTemplate updateTemplate(long id, TaskForm form, AppUser me) {
        Permissions.require(me.isParent());
        TaskTemplate template = template(id);
        RecurrenceRule rule = form.rule();
        if (rule == null) {
            throw new BusinessException("error_invalid_repeat");
        }
        AppUser assignee = activeUser(form.assigneeId == null ? template.assignee.id : form.assigneeId);
        applyTemplate(template, form, rule, assignee, me);
        for (Task task : Task.<Task>list("template = ?1 and date >= ?2 and status = ?3", template, time.today(), TaskStatus.TODO)) {
            if (!template.matches(task.date)) {
                removeTask(task);
                continue;
            }
            HistoryService.Snapshot before = HistoryService.Snapshot.of(task);
            if (!task.assignee.id.equals(assignee.id)) {
                task.sortOrder = nextSortOrder(assignee, task.date);
            }
            task.title = template.title;
            task.description = template.description;
            task.assignee = assignee;
            task.points = template.points;
            task.primary = template.primary;
            task.emoji = template.emoji;
            task.timeOfDay = template.timeOfDay;
            task.durationMinutes = template.durationMinutes;
            task.primary = template.primary;
            task.notified = isPastDue(task);
            List<String> changes = before.changes(HistoryService.Snapshot.of(task));
            if (!changes.isEmpty()) {
                history.record(task, me, TaskEvent.Type.SERIES_EDITED, String.join(",", changes));
            }
        }
        days.invalidate();
        return template;
    }

    private void applyTemplate(TaskTemplate template, TaskForm form, RecurrenceRule rule, AppUser assignee, AppUser me) {
        template.title = form.cleanTitle();
        template.description = form.cleanDescription();
        template.assignee = assignee;
        template.points = pointsFor(form, me);
        template.primary = form.primaryFor(me.isParent());
        template.rule = rule;
        template.timeOfDay = form.parsedTime();
        template.durationMinutes = form.cleanDuration();
        template.emoji = form.cleanEmoji();
        template.endDate = form.parsedEndDate();
        template.daysMask = 0;
        template.dayOfMonth = null;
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
    }

    public TaskTemplate template(long id) {
        TaskTemplate template = TaskTemplate.findById(id);
        if (template == null) {
            throw new BusinessException("error_not_found");
        }
        return template;
    }

    @Transactional
    public Task update(long id, TaskForm form, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canEdit(me, task));
        HistoryService.Snapshot before = HistoryService.Snapshot.of(task);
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
        if (me.isParent() && !task.isExtra()) {
            task.primary = form.primaryFor(true);
        }
        task.notified = isPastDue(task);
        List<String> changes = before.changes(HistoryService.Snapshot.of(task));
        if (!changes.isEmpty()) {
            history.record(task, me, TaskEvent.Type.EDITED, String.join(",", changes));
        }
        return task;
    }

    @Transactional
    public void delete(long id, AppUser me) {
        Task task = find(id);
        Permissions.require(Permissions.canEdit(me, task));
        removeTask(task);
    }

    /** Deletes a task with everything that hangs on it (photos, comments, history). */
    private void removeTask(Task task) {
        attachments.deleteAllOf(task);
        TaskComment.delete("task", task);
        TaskEvent.delete("task", task);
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
        setStatus(task, status, me);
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
        setStatus(task, task.status == TaskStatus.TODO ? TaskStatus.DOING : TaskStatus.DONE, me);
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
        setStatus(task, task.status == TaskStatus.DONE ? TaskStatus.DOING : TaskStatus.TODO, me);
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
            setStatus(task, target, me);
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
            history.record(task, me, TaskEvent.Type.TIMER_STARTED);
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
            history.record(task, me, TaskEvent.Type.TIMER_PAUSED);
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
        history.record(task, me, TaskEvent.Type.TIMER_RESET);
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

    private void setStatus(Task task, TaskStatus status, AppUser me) {
        if (status == TaskStatus.DONE && task.status != TaskStatus.DONE) {
            task.completedAt = time.instant();
        } else if (status != TaskStatus.DONE) {
            task.completedAt = null;
        }
        TaskStatus before = task.status;
        task.status = status;
        history.moved(task, me, before);
    }

    @Transactional
    public Task approve(long id, AppUser parent) {
        Task task = find(id);
        Permissions.require(Permissions.canApprove(parent, task));
        task.status = TaskStatus.APPROVED;
        task.approvedBy = parent;
        points.creditTask(task, parent);
        history.record(task, parent, TaskEvent.Type.APPROVED);
        return task;
    }

    /** Sends a "done" task back to Doing, e.g. when the room is not really clean yet. */
    @Transactional
    public Task reject(long id, AppUser parent) {
        Task task = find(id);
        Permissions.require(Permissions.canApprove(parent, task));
        task.status = TaskStatus.DOING;
        task.completedAt = null;
        history.record(task, parent, TaskEvent.Type.SENT_BACK);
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
        history.record(task, me, TaskEvent.Type.PLANNED, date == null ? "" : date.toString());
        return task;
    }

    /**
     * Puts an extra from the catalog on the kid's board for today, with its description ("so sieht
     * fertig aus") and points. Never a duty. Checks happen in {@link ExtraService}.
     */
    public Task createFromChore(Chore chore, AppUser kid, AppUser actor) {
        Task task = new Task();
        task.chore = chore;
        task.title = chore.title;
        task.emoji = chore.emoji;
        task.description = chore.description;
        task.points = chore.points;
        task.durationMinutes = chore.durationMinutes;
        task.primary = false;
        task.assignee = kid;
        task.creator = actor;
        task.date = time.today();
        task.originalDate = task.date;
        task.status = TaskStatus.TODO;
        task.sortOrder = nextSortOrder(kid, task.date);
        task.createdAt = time.instant();
        task.notified = true;
        task.persist();
        history.record(task, actor, TaskEvent.Type.CREATED, "chore");
        return task;
    }

    @Transactional
    public TaskComment comment(long taskId, String text, AppUser me) {
        String clean = TaskForm.blankToNull(text, 2000);
        if (clean == null) {
            throw new BusinessException("error_comment_empty");
        }
        Task task = find(taskId);
        Permissions.require(Permissions.canContribute(me, task));
        TaskComment comment = new TaskComment();
        comment.task = task;
        comment.author = me;
        comment.text = clean;
        comment.createdAt = time.instant();
        comment.persist();
        history.record(task, me, TaskEvent.Type.COMMENTED, clean.length() > 120 ? clean.substring(0, 119) + "…" : clean);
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
            removeTask(task);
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

    /** Kids' own tasks start without points (a parent can add some); parents choose freely. */
    private int pointsFor(TaskForm form, AppUser me) {
        if (!me.isParent()) {
            return 0;
        }
        if (form.points == null) {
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
