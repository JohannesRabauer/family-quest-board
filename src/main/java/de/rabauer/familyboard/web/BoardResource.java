package de.rabauer.familyboard.web;

import java.time.LocalDate;
import java.util.List;

import org.jboss.resteasy.reactive.RestQuery;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.TaskStatus;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.security.Roles;
import de.rabauer.familyboard.service.DayService;
import de.rabauer.familyboard.service.PointsService;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;

@Path("/")
@RolesAllowed({Roles.PARENT, Roles.CHILD})
public class BoardResource {

    /** One member on the family page; {@code waiting} = finished tasks a parent still has to approve. */
    public record FamilyMember(BoardService.Board board, int balance, long waiting) {
    }

    @Inject
    Template board;

    @Inject
    Template family;

    @Inject
    Views views;

    @Inject
    BoardService boards;

    @Inject
    DayService days;

    @Inject
    PointsService points;

    @GET
    public Response root() {
        return Views.redirect("/board");
    }

    @GET
    @Path("board")
    public TemplateInstance board(@RestQuery String date, @RestQuery Long user) {
        AppUser me = views.me();
        LocalDate day = views.dateOrToday(date);
        days.ensure(day);
        AppUser owner = user == null ? me : Views.activeUser(user);
        return views.page(board, owner.id.equals(me.id) ? "board" : "family")
                .data("board", boards.board(me, owner, day))
                .data("backlog", boards.backlog(me, owner))
                .data("date", day)
                .data("prev", day.minusDays(1))
                .data("next", day.plusDays(1))
                .data("mine", owner.id.equals(me.id))
                .data("members", AppUser.listActive());
    }

    @GET
    @Path("family")
    public TemplateInstance family(@RestQuery String date) {
        AppUser me = views.me();
        LocalDate day = views.dateOrToday(date);
        days.ensure(day);
        List<FamilyMember> members = AppUser.listActive().stream()
                .map(user -> new FamilyMember(boards.board(me, user, day), points.available(user),
                        user.isChild() ? Task.count("assignee = ?1 and status = ?2", user, TaskStatus.DONE) : 0))
                .toList();
        return views.page(family, "family")
                .data("members", members)
                .data("date", day)
                .data("prev", day.minusDays(1))
                .data("next", day.plusDays(1));
    }
}
