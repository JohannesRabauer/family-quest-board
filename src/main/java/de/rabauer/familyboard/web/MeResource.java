package de.rabauer.familyboard.web;

import java.util.Map;

import org.jboss.resteasy.reactive.RestForm;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.push.PushService;
import de.rabauer.familyboard.security.Roles;
import de.rabauer.familyboard.i18n.Messages;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/** Personal settings (language, notifications) and the Web Push endpoints. */
@Path("/")
@RolesAllowed({Roles.PARENT, Roles.CHILD})
public class MeResource {

    public record SubscriptionKeys(String p256dh, String auth) {
    }

    public record SubscriptionRequest(String endpoint, SubscriptionKeys keys) {
    }

    @Inject
    Template me;

    @Inject
    Views views;

    @Inject
    PushService push;

    @GET
    @Path("me")
    public TemplateInstance settings() {
        return views.page(me, "me");
    }

    @POST
    @Path("me/locale")
    @Transactional
    public Response locale(@RestForm String lang) {
        AppUser user = AppUser.findById(views.me().id);
        user.locale = "en".equals(lang) ? "en" : "de";
        return Views.redirect(views.safeReferer("/board"));
    }

    @POST
    @Path("me/settings")
    @Transactional
    public Response save(@RestForm boolean morningSummary) {
        AppUser user = AppUser.findById(views.me().id);
        user.morningSummary = morningSummary;
        return Views.redirect("/me?saved=true");
    }

    @GET
    @Path("push/public-key")
    @Produces(MediaType.TEXT_PLAIN)
    public String publicKey() {
        return push.publicKey();
    }

    @POST
    @Path("push/subscribe")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response subscribe(SubscriptionRequest request) {
        if (request == null || request.keys() == null) {
            return Response.status(Response.Status.BAD_REQUEST).build();
        }
        try {
            push.subscribe(views.me(), request.endpoint(), request.keys().p256dh(), request.keys().auth());
        } catch (IllegalArgumentException e) {
            return Response.status(Response.Status.BAD_REQUEST).build();
        }
        return Response.noContent().build();
    }

    @POST
    @Path("push/unsubscribe")
    @Consumes(MediaType.APPLICATION_JSON)
    public Response unsubscribe(SubscriptionRequest request) {
        if (request != null && request.endpoint() != null) {
            push.unsubscribe(views.me(), request.endpoint());
        }
        return Response.noContent().build();
    }

    @POST
    @Path("push/test")
    @Produces(MediaType.APPLICATION_JSON)
    public Map<String, Integer> test() {
        AppUser user = views.me();
        var msg = Messages.of(user.locale);
        return Map.of("delivered", push.send(user, msg.push_test_title(), msg.push_test_body(), "/me"));
    }
}
