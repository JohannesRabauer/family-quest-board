package de.rabauer.familyboard.web;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskAttachment;
import de.rabauer.familyboard.model.TaskComment;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.service.Permissions;
import de.rabauer.familyboard.service.TimeService;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

/** Builds the view model of a daily board. */
@ApplicationScoped
public class BoardService {

    @Inject
    TimeService time;

    /** A task card plus what the viewer may do with it; {@code remainingSeconds} is set while a timer runs. */
    public record Card(Task task, boolean canMove, boolean canEdit, boolean canApprove, long comments, Long remainingSeconds,
            Photos photos) {
    }

    /** How many photos a task has and which one is shown on its card. */
    public record Photos(long count, Long coverId) {

        static final Photos NONE = new Photos(0, null);
    }

    public record Board(AppUser owner, LocalDate date, boolean editable, List<Card> todo, List<Card> doing, List<Card> done) {

        public int total() {
            return todo.size() + doing.size() + done.size();
        }

        public int percentDone() {
            return total() == 0 ? 0 : done.size() * 100 / total();
        }
    }

    public Board board(AppUser me, AppUser owner, LocalDate date) {
        List<Task> tasks = Task.listForBoard(owner, date);
        Map<Long, Long> comments = commentCounts(tasks);
        Map<Long, Photos> photos = photos(tasks);
        List<Card> todo = new ArrayList<>();
        List<Card> doing = new ArrayList<>();
        List<Card> done = new ArrayList<>();
        for (Task task : tasks) {
            Card card = card(me, task, comments, photos);
            switch (task.status.column()) {
                case TODO -> todo.add(card);
                case DOING -> doing.add(card);
                default -> done.add(card);
            }
        }
        boolean editable = me.isParent() || me.id.equals(owner.id);
        return new Board(owner, date, editable, todo, doing, done);
    }

    public List<Card> backlog(AppUser me, AppUser owner) {
        List<Task> tasks = Task.listBacklog(owner);
        Map<Long, Long> comments = commentCounts(tasks);
        Map<Long, Photos> photos = photos(tasks);
        return tasks.stream().map(task -> card(me, task, comments, photos)).toList();
    }

    public Card card(AppUser me, Task task) {
        return card(me, task, commentCounts(List.of(task)), photos(List.of(task)));
    }

    private Card card(AppUser me, Task task, Map<Long, Long> comments, Map<Long, Photos> photos) {
        return new Card(task, Permissions.canMove(me, task), Permissions.canEdit(me, task),
                Permissions.canApprove(me, task), comments.getOrDefault(task.id, 0L), task.remainingSeconds(time.instant()),
                photos.getOrDefault(task.id, Photos.NONE));
    }

    /** Photos per task in one query: their number and the first one as the card's cover. */
    public static Map<Long, Photos> photos(List<Task> tasks) {
        Map<Long, Photos> photos = new HashMap<>();
        if (tasks.isEmpty()) {
            return photos;
        }
        List<Object[]> rows = TaskAttachment.find("select task.id, count(*), min(id) from TaskAttachment where task in ?1 group by task.id", tasks)
                .project(Object[].class).list();
        for (Object[] row : rows) {
            photos.put((Long) row[0], new Photos((Long) row[1], (Long) row[2]));
        }
        return photos;
    }

    private static Map<Long, Long> commentCounts(List<Task> tasks) {
        Map<Long, Long> counts = new HashMap<>();
        if (tasks.isEmpty()) {
            return counts;
        }
        List<Object[]> rows = TaskComment.find("select task.id, count(*) from TaskComment where task in ?1 group by task.id", tasks)
                .project(Object[].class).list();
        for (Object[] row : rows) {
            counts.put((Long) row[0], (Long) row[1]);
        }
        return counts;
    }

    public static List<TaskStatus> columns() {
        return List.of(TaskStatus.TODO, TaskStatus.DOING, TaskStatus.DONE);
    }
}
