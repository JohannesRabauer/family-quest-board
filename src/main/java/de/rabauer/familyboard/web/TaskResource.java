package de.rabauer.familyboard.web;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Role;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskAttachment;
import de.rabauer.familyboard.model.TaskComment;
import de.rabauer.familyboard.model.TaskEvent;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.model.TaskTemplate;
import de.rabauer.familyboard.security.Roles;
import de.rabauer.familyboard.service.BusinessException;
import de.rabauer.familyboard.service.Permissions;
import de.rabauer.familyboard.service.AttachmentService;
import de.rabauer.familyboard.service.TaskForm;
import de.rabauer.familyboard.service.TaskService;
import de.rabauer.familyboard.service.TimeService;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.BeanParam;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

@Path("/tasks")
@RolesAllowed({Roles.PARENT, Roles.CHILD})
public class TaskResource {

    @Inject
    Template taskForm;

    @Inject
    Template taskDetail;

    @Inject
    Template taskHistory;

    @Inject
    Template comment;

    @Inject
    Views views;

    @Inject
    TaskService tasks;

    @Inject
    BoardService boards;

    @Inject
    TimeService time;

    @Inject
    AttachmentService attachments;

    /** Quick picks for a task's length in minutes; any other value can be typed in. */
    static final List<Integer> DURATIONS = List.of(10, 15, 30);

    /** Suggested symbols; any other one can be typed in. */
    static final List<String> EMOJIS = List.of("📚", "🧹", "🛏️", "🐕", "🍳", "🦷", "🎹", "🎸", "⌨️", "⚽", "🛒", "🌱", "🧺", "🎨");

    /** What the task form shows: a new task, an existing task, or a recurring task's series. */
    public record FormValues(String mode, String action, String cancel, String title, String emoji, Long assigneeId,
            LocalDate date, String time, Integer duration, int points, boolean primary, String description, String repeat,
            Set<Integer> days, Integer dayOfMonth, LocalDate endDate) {
    }

    /** An earlier task offered as a starting point ("wie vorher") in the new-task form. */
    public record Recent(String title, String emoji, Long assigneeId, String time, Integer duration, int points, boolean primary,
            String description) {
    }

    /** How many earlier tasks the new-task form offers. */
    static final int RECENT = 8;

    @GET
    @Path("new")
    public TemplateInstance newTask(@RestQuery String date, @RestQuery Long assignee, @RestQuery boolean backlog) {
        AppUser me = views.me();
        LocalDate day = backlog ? null : views.dateOrToday(date);
        // Kids only create tasks for themselves.
        Long assigneeId = assignee == null || me.isChild() ? me.id : assignee;
        return form(new FormValues("new", "/tasks", "/board", null, null, assigneeId, day, null, null, 5, me.isParent(), null, null,
                Set.of(1, 2, 3, 4, 5), null, null))
                .data("recent", recent(me));
    }

    @GET
    @Path("{id}/edit")
    public TemplateInstance edit(@RestPath long id) {
        Task task = tasks.find(id);
        Permissions.require(Permissions.canEdit(views.me(), task));
        return form(new FormValues("edit", "/tasks/" + id, "/tasks/" + id, task.title, task.emoji, task.assignee.id, task.date,
                task.timeOfDay == null ? null : Formats.hm(task.timeOfDay), task.durationMinutes, task.points, task.primary,
                task.description, null, Set.of(), null, null));
    }

    /** A recurring task's series (parents): the same form, with the repeat rule open. */
    @GET
    @Path("series/{id}/edit")
    @RolesAllowed(Roles.PARENT)
    public TemplateInstance editSeries(@RestPath long id, @RestQuery Long from) {
        TaskTemplate t = tasks.template(id);
        Set<Integer> days = t.days().stream().map(java.time.DayOfWeek::getValue).collect(java.util.stream.Collectors.toSet());
        String back = from == null ? "/admin#recurring" : "/tasks/" + from;
        return form(new FormValues("series", "/tasks/series/" + id + (from == null ? "" : "?from=" + from), back, t.title, t.emoji,
                t.assignee.id, null, t.timeOfDay == null ? null : Formats.hm(t.timeOfDay), t.durationMinutes, t.points,
                t.primary, t.description, t.rule.name(), days, t.dayOfMonth, t.endDate));
    }

    @POST
    @Path("series/{id}")
    @RolesAllowed(Roles.PARENT)
    public Response updateSeries(@RestPath long id, @RestQuery Long from, @BeanParam TaskForm form) {
        tasks.updateTemplate(id, form, views.me());
        return Views.redirect(from == null ? "/admin?saved=" + id + "#recurring" : "/tasks/" + from);
    }

    /**
     * The latest different tasks (by title) to start from: for parents everything parents created,
     * for kids their own. Recurring tasks and extras come back by themselves, so they are left out.
     */
    static List<Recent> recent(AppUser me) {
        List<Task> latest = me.isParent()
                ? Task.find("creator.role = ?1 and template is null and chore is null order by createdAt desc", Role.PARENT).page(0, 80).list()
                : Task.find("creator = ?1 and template is null and chore is null order by createdAt desc", me).page(0, 80).list();
        java.util.Map<String, Recent> byTitle = new java.util.LinkedHashMap<>();
        for (Task t : latest) {
            byTitle.putIfAbsent(t.title.toLowerCase(java.util.Locale.ROOT), new Recent(t.title, t.emoji, t.assignee.id,
                    t.timeOfDay == null ? null : Formats.hm(t.timeOfDay), t.durationMinutes, t.points, t.primary, t.description));
            if (byTitle.size() == RECENT) {
                break;
            }
        }
        return List.copyOf(byTitle.values());
    }

    private TemplateInstance form(FormValues values) {
        return views.page(taskForm, "board")
                .data("f", values)
                .data("users", AppUser.listActive())
                .data("weekdays", List.of(java.time.DayOfWeek.values()))
                .data("emojis", EMOJIS)
                .data("customEmoji", values.emoji() != null && !EMOJIS.contains(values.emoji()))
                .data("durations", DURATIONS)
                .data("recent", List.of());
    }

    /** Who did what to the task; shown in a dialog on the task page (or as a page without JavaScript). */
    @GET
    @Path("{id}/history")
    public TemplateInstance history(@RestPath long id) {
        Task task = tasks.find(id);
        return views.page(taskHistory, "board")
                .data("t", task)
                .data("events", TaskEvent.listFor(task));
    }

    @POST
    public Response create(@BeanParam TaskForm form) {
        Task task = tasks.create(form, views.me());
        if (task != null && form.photos != null) {
            attachments.add(task.id, form.photos, views.me());
        }
        if (task == null) {
            return Views.redirect("/board?user=" + form.assigneeId);
        }
        if (task.date == null) {
            return Views.redirect("/board?user=" + task.assignee.id + "#backlog");
        }
        return Views.redirect("/board?date=" + task.date + "&user=" + task.assignee.id);
    }

    @GET
    @Path("{id}")
    public TemplateInstance detail(@RestPath long id) {
        AppUser me = views.me();
        Task task = tasks.find(id);
        return views.page(taskDetail, "board")
                .data("card", boards.card(me, task))
                .data("comments", TaskComment.listFor(task))
                .data("photos", TaskAttachment.listFor(task))
                .data("canComment", Permissions.canContribute(me, task))
                .data("canAddPhotos", AttachmentService.canAdd(me, task));
    }

    @POST
    @Path("{id}")
    public Response update(@RestPath long id, @BeanParam TaskForm form) {
        tasks.update(id, form, views.me());
        return Views.redirect("/tasks/" + id);
    }

    @POST
    @Path("{id}/delete")
    public Response delete(@RestPath long id) {
        Task task = tasks.find(id);
        String target = task.date == null ? "/board?user=" + task.assignee.id
                : "/board?date=" + task.date + "&user=" + task.assignee.id;
        tasks.delete(id, views.me());
        return views.done(target);
    }

    /** Drag and drop: new column plus the order of the cards in it (comma-separated ids). */
    @POST
    @Path("{id}/move")
    @Produces(MediaType.APPLICATION_JSON)
    public Map<String, Object> move(@RestPath long id, @RestForm String status, @RestForm String order) {
        TaskStatus target;
        try {
            target = TaskStatus.valueOf(status);
        } catch (RuntimeException e) {
            throw new BusinessException("error_invalid_status");
        }
        List<Long> ids = new ArrayList<>();
        if (order != null && !order.isBlank()) {
            for (String part : order.split(",")) {
                try {
                    ids.add(Long.parseLong(part.trim()));
                } catch (NumberFormatException ignored) {
                    // skip placeholders
                }
            }
        }
        Task task = tasks.move(id, target, ids, views.me());
        return moved(task);
    }

    /** The "next column" button on a card, for phones where dragging is fiddly. */
    @POST
    @Path("{id}/advance")
    @Produces(MediaType.APPLICATION_JSON)
    public Map<String, Object> advance(@RestPath long id) {
        Task task = tasks.advance(id, views.me());
        return moved(task);
    }

    /** The "back" button on a card: one column to the left. */
    @POST
    @Path("{id}/back")
    @Produces(MediaType.APPLICATION_JSON)
    public Map<String, Object> back(@RestPath long id) {
        return moved(tasks.back(id, views.me()));
    }

    /**
     * The "start now" / "finished" / "back" buttons on the detail page. Scripts get JSON and animate,
     * plain form posts are redirected back to the task.
     */
    @POST
    @Path("{id}/step")
    public Response step(@RestPath long id, @RestForm String to) {
        TaskStatus target;
        try {
            target = TaskStatus.valueOf(to);
        } catch (RuntimeException e) {
            throw new BusinessException("error_invalid_status");
        }
        Task task = tasks.step(id, target, views.me());
        if (views.wantsJson()) {
            return Response.ok(moved(task), MediaType.APPLICATION_JSON).build();
        }
        return Views.redirect("/tasks/" + id);
    }

    /** The timer's own buttons: {@code start}, {@code pause} or {@code reset} (the page asks before a reset). */
    @POST
    @Path("{id}/timer/{action}")
    public Response timer(@RestPath long id, @RestPath String action) {
        Task task = switch (action) {
            case "start" -> tasks.startTimer(id, views.me());
            case "pause" -> tasks.pauseTimer(id, views.me());
            case "reset" -> tasks.resetTimer(id, views.me());
            default -> throw new BusinessException("error_not_found");
        };
        if (views.wantsJson()) {
            return Response.ok(moved(task), MediaType.APPLICATION_JSON).build();
        }
        return Views.redirect("/tasks/" + id);
    }

    private Map<String, Object> moved(Task task) {
        Map<String, Object> result = new HashMap<>();
        result.put("status", task.status.name());
        result.put("awaitingApproval", task.isAwaitingApproval());
        result.put("points", task.points);
        Long remaining = task.remainingSeconds(time.instant());
        if (remaining != null) {
            result.put("remainingSeconds", remaining);
            result.put("timerRunning", task.isTimerRunning());
        }
        return result;
    }

    @POST
    @Path("{id}/approve")
    @RolesAllowed(Roles.PARENT)
    public Response approve(@RestPath long id) {
        tasks.approve(id, views.me());
        return views.back("/approvals");
    }

    @POST
    @Path("{id}/reject")
    @RolesAllowed(Roles.PARENT)
    public Response reject(@RestPath long id) {
        tasks.reject(id, views.me());
        return views.back("/approvals");
    }

    /** Moves a task to a day ({@code date}) or into the backlog (empty {@code date}). */
    @POST
    @Path("{id}/plan")
    public Response plan(@RestPath long id, @RestForm String date) {
        LocalDate day = date == null || date.isBlank() ? null : views.dateOrToday(date);
        Task task = tasks.plan(id, day, views.me());
        return views.back("/board?user=" + task.assignee.id);
    }

    /** One or more photos ({@code photos}); scripts get JSON, plain form posts go back to the task. */
    @POST
    @Path("{id}/photos")
    public Response upload(@RestPath long id, @RestForm("photos") List<FileUpload> photos) {
        List<TaskAttachment> added = attachments.add(id, photos, views.me());
        if (views.wantsJson()) {
            return Response.ok(Map.of("ids", added.stream().map(a -> a.id).toList()), MediaType.APPLICATION_JSON).build();
        }
        return Views.redirect("/tasks/" + id + "#photos");
    }

    @POST
    @Path("{id}/comments")
    @Produces(MediaType.TEXT_HTML)
    public Object addComment(@RestPath long id, @RestForm String text) {
        AppUser me = views.me();
        TaskComment created = tasks.comment(id, text, me);
        if (views.isHtmx()) {
            return comment.data("c", created).data("loc", me.javaLocale()).setLocale(me.javaLocale());
        }
        return Views.redirect("/tasks/" + id + "#comments");
    }
}
