package de.rabauer.familyboard.web;

import java.util.List;

import org.jboss.resteasy.reactive.RestForm;
import org.jboss.resteasy.reactive.RestPath;
import org.jboss.resteasy.reactive.multipart.FileUpload;

import de.rabauer.familyboard.model.Chore;
import de.rabauer.familyboard.model.PointEntry;
import de.rabauer.familyboard.model.Reward;
import de.rabauer.familyboard.security.Roles;
import de.rabauer.familyboard.service.AttachmentService;
import de.rabauer.familyboard.service.BusinessException;
import de.rabauer.familyboard.service.TaskForm;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;

/** Parents create and edit extra chores (/chores) and rewards (/shop): title, emoji, points or price. */
@Path("/")
@RolesAllowed(Roles.PARENT)
public class CatalogResource {

    /** One catalog entry as the form sees it; {@code id} is null for a new one. */
    public record Item(Long id, String title, String emoji, int value, boolean active, Integer duration, String description,
            boolean needsPermission, boolean hasPhoto) {
    }

    static final List<String> EMOJIS = List.of(
            "🐕", "🐈", "🍳", "🍽️", "🧽", "🧹", "🧺", "🛏️", "🗑️", "🌱", "🚗", "🛒",
            "📚", "✏️", "⌨️", "🎹", "🎸", "⚽", "🚲", "🧩", "🎨", "🦷", "🛁", "👕", "🧸",
            "📺", "🎮", "📱", "🎲", "🍦", "🍕", "🍫", "🍿", "🎬", "🏊", "🎢", "🛝",
            "⛺", "🎁", "💶", "⭐", "🏆", "❤️");

    @Inject
    Template catalogForm;

    @Inject
    Views views;

    @Inject
    AttachmentService attachments;

    @GET
    @Path("chores/new")
    public TemplateInstance newChore() {
        return form("chore", new Item(null, "", "🧩", 10, true, null, null, false, false));
    }

    @GET
    @Path("chores/{id}/edit")
    public TemplateInstance editChore(@RestPath long id) {
        Chore chore = chore(id);
        return form("chore", new Item(chore.id, chore.title, chore.emoji, chore.points, chore.active, chore.durationMinutes, chore.description,
                chore.needsPermission, chore.photoName != null));
    }

    @POST
    @Path("chores/save")
    @Transactional
    public Response saveChore(@RestForm Long id, @RestForm String title, @RestForm String emoji,
            @RestForm int value, @RestForm boolean active, @RestForm Integer duration, @RestForm String description,
            @RestForm boolean needsPermission, @RestForm("photo") FileUpload photo, @RestForm boolean removePhoto) {
        Chore chore = id == null ? new Chore() : chore(id);
        chore.title = title(title);
        chore.emoji = emoji(emoji);
        chore.points = Math.max(0, Math.min(value, 1000));
        chore.active = active;
        chore.durationMinutes = TaskForm.cleanDuration(duration);
        chore.description = TaskForm.blankToNull(description, 2000);
        chore.needsPermission = needsPermission;
        if (removePhoto || (photo != null && photo.size() > 0)) {
            attachments.deleteImage(chore.photoName, chore.photoThumb);
            chore.photoName = null;
            chore.photoThumb = null;
        }
        if (photo != null && photo.size() > 0) {
            AttachmentService.StoredImage image = attachments.saveImage(photo);
            chore.photoName = image.name();
            chore.photoThumb = image.thumb();
        }
        chore.persist();
        return Views.redirect("/chores?saved=" + chore.id);
    }

    @POST
    @Path("chores/{id}/delete")
    @Transactional
    public Response deleteChore(@RestPath long id) {
        Chore chore = chore(id);
        attachments.deleteImage(chore.photoName, chore.photoThumb);
        chore.delete();
        return Views.redirect("/chores");
    }

    @GET
    @Path("shop/new")
    public TemplateInstance newReward() {
        return form("reward", new Item(null, "", "🎁", 20, true, null, null, false, false));
    }

    @GET
    @Path("shop/{id}/edit")
    public TemplateInstance editReward(@RestPath long id) {
        Reward reward = reward(id);
        return form("reward", new Item(reward.id, reward.title, reward.emoji, reward.cost, reward.active, null, null, false, false));
    }

    @POST
    @Path("shop/save")
    @Transactional
    public Response saveReward(@RestForm Long id, @RestForm String title, @RestForm String emoji,
            @RestForm int value, @RestForm boolean active) {
        Reward reward = id == null ? new Reward() : reward(id);
        reward.title = title(title);
        reward.emoji = emoji(emoji);
        reward.cost = Math.max(1, Math.min(value, 10000));
        reward.active = active;
        reward.persist();
        return Views.redirect("/shop?saved=" + reward.id);
    }

    /** Rewards that were already redeemed stay in the ledger, so they are only hidden. */
    @POST
    @Path("shop/{id}/delete")
    @Transactional
    public Response deleteReward(@RestPath long id) {
        Reward reward = reward(id);
        if (PointEntry.count("reward", reward) > 0) {
            reward.active = false;
        } else {
            reward.delete();
        }
        return Views.redirect("/shop");
    }

    private TemplateInstance form(String kind, Item item) {
        return views.page(catalogForm, "chore".equals(kind) ? "chores" : "shop")
                .data("kind", kind)
                .data("item", item)
                .data("emojis", EMOJIS)
                .data("durations", TaskResource.DURATIONS)
                .data("customEmoji", item.emoji() != null && !EMOJIS.contains(item.emoji()));
    }

    private static Chore chore(long id) {
        Chore chore = Chore.findById(id);
        if (chore == null) {
            throw new BusinessException("error_not_found");
        }
        return chore;
    }

    private static Reward reward(long id) {
        Reward reward = Reward.findById(id);
        if (reward == null) {
            throw new BusinessException("error_not_found");
        }
        return reward;
    }

    private static String title(String value) {
        if (value == null || value.isBlank()) {
            throw new BusinessException("error_title_required");
        }
        String v = value.strip();
        return v.length() > 200 ? v.substring(0, 200) : v;
    }

    private static String emoji(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String v = value.strip();
        return v.length() > 16 ? v.substring(0, 16) : v;
    }
}
