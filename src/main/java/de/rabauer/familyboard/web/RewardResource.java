package de.rabauer.familyboard.web;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.RestQuery;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.PointEntry;
import de.rabauer.familyboard.model.PointReason;
import de.rabauer.familyboard.model.Reward;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.model.TaskAttachment;
import de.rabauer.familyboard.security.Roles;
import de.rabauer.familyboard.service.BusinessException;
import de.rabauer.familyboard.service.PointsService;
import de.rabauer.familyboard.service.TaskService;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;

/** Chore catalog, reward shop, points ledger and the parents' approval inbox. */
@Path("/")
@RolesAllowed({Roles.PARENT, Roles.CHILD})
public class RewardResource {

    @Inject
    Template chores;

    @Inject
    Template shop;

    @Inject
    Template points;

    @Inject
    Template approvals;

    @Inject
    Views views;

    @Inject
    TaskService tasks;

    @Inject
    PointsService ledger;

    @GET
    @Path("chores")
    public TemplateInstance chores(@RestQuery Long saved) {
        boolean parent = views.me().isParent();
        return views.page(chores, "chores")
                .data("chores", parent ? Chore.listAllSorted() : Chore.listActive())
                .data("saved", saved == null ? 0L : saved);
    }

    @POST
    @Path("chores/{id}/pick")
    public Response pick(@RestPath long id) {
        tasks.pickChore(id, views.me());
        return Views.redirect("/board?picked=1");
    }

    @GET
    @Path("shop")
    public TemplateInstance shop(@RestQuery boolean redeemed, @RestQuery Long saved) {
        AppUser me = views.me();
        return views.page(shop, "shop")
                .data("rewards", me.isParent() ? Reward.listAllSorted() : Reward.listActive())
                .data("saved", saved == null ? 0L : saved)
                .data("pending", PointEntry.list("user = ?1 and reason = ?2 and confirmed = false order by createdAt", me, PointReason.REDEEM))
                .data("redeemed", redeemed);
    }

    @POST
    @Path("shop/{id}/redeem")
    @RolesAllowed(Roles.CHILD)
    public Response redeem(@RestPath long id) {
        Reward reward = Reward.findById(id);
        if (reward == null) {
            throw new BusinessException("error_not_found");
        }
        ledger.redeem(views.me(), reward);
        return Views.redirect("/shop?redeemed=true");
    }

    @GET
    @Path("points")
    public TemplateInstance points(@RestQuery Long user) {
        AppUser me = views.me();
        AppUser owner = user == null ? me : Views.activeUser(user);
        if (!me.isParent() && !owner.id.equals(me.id)) {
            throw new BusinessException("error_forbidden");
        }
        return views.page(points, "points")
                .data("owner", owner)
                .data("ownerBalance", ledger.available(owner))
                .data("entries", PointEntry.listFor(owner))
                .data("users", AppUser.listActive());
    }

    @POST
    @Path("points/adjust")
    @RolesAllowed(Roles.PARENT)
    public Response adjust(@RestForm Long userId, @RestForm Integer delta, @RestForm String note) {
        ledger.adjust(Views.activeUser(userId), delta == null ? 0 : delta, note == null || note.isBlank() ? null : note.strip(), views.me());
        return Views.redirect("/points?user=" + userId);
    }

    @GET
    @Path("approvals")
    @RolesAllowed(Roles.PARENT)
    public TemplateInstance approvals() {
        List<Task> waiting = Task.listAwaitingApproval();
        Map<Long, List<TaskAttachment>> photos = new HashMap<>();
        if (!waiting.isEmpty()) {
            TaskAttachment.<TaskAttachment>list(
                    "task in ?1 order by createdAt, id", waiting)
                    .forEach(a -> photos.computeIfAbsent(a.task.id, id -> new ArrayList<>()).add(a));
        }
        return views.page(approvals, "approvals")
                .data("tasks", waiting)
                .data("photos", photos)
                .data("redemptions", PointEntry.listPendingRedemptions());
    }

    @POST
    @Path("approvals/redemptions/{id}/confirm")
    @RolesAllowed(Roles.PARENT)
    public Response confirm(@RestPath long id) {
        ledger.confirmRedemption(id);
        return views.back("/approvals");
    }

    @POST
    @Path("approvals/redemptions/{id}/decline")
    @RolesAllowed(Roles.PARENT)
    public Response decline(@RestPath long id) {
        ledger.declineRedemption(id);
        return views.back("/approvals");
    }
}
