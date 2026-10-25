package de.rabauer.familyboard.web;

import java.net.URI;
import java.time.LocalDate;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.model.PointEntry;
import de.rabauer.familyboard.model.Task;
import de.rabauer.familyboard.security.CurrentUser;
import de.rabauer.familyboard.service.BusinessException;
import de.rabauer.familyboard.service.PointsService;
import de.rabauer.familyboard.service.StreakService;
import de.rabauer.familyboard.service.TimeService;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import jakarta.enterprise.context.RequestScoped;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

/** Adds what every page needs (user, points, streak, locale, navigation) to a template. */
@RequestScoped
public class Views {

    @Inject
    CurrentUser current;

    @Inject
    PointsService points;

    @Inject
    StreakService streaks;

    @Inject
    TimeService time;

    @Inject
    HttpHeaders headers;

    public TemplateInstance page(Template template, String nav) {
        AppUser me = current.get();
        long approvals = me.isParent() ? Task.listAwaitingApproval().size() + PointEntry.listPendingRedemptions().size()
                + de.rabauer.familyboard.model.ChoreRequest.count() : 0;
        return template.data("me", me)
                .data("nav", nav)
                .data("balance", points.available(me))
                .data("streak", streaks.streak(me))
                .data("approvalCount", approvals)
                .data("loc", me.javaLocale())
                .data("today", time.today())
                .setLocale(me.javaLocale());
    }

    public AppUser me() {
        return current.get();
    }

    public boolean wantsJson() {
        String accept = headers.getHeaderString(HttpHeaders.ACCEPT);
        return accept != null && accept.contains("application/json");
    }

    public boolean isHtmx() {
        return headers.getHeaderString("HX-Request") != null;
    }

    /** After a form post: refresh the page for htmx requests, otherwise redirect. */
    public Response done(String location) {
        if (isHtmx()) {
            return Response.ok().header("HX-Refresh", "true").build();
        }
        return redirect(location);
    }

    public Response back(String fallback) {
        return done(safeReferer(fallback));
    }

    public static Response redirect(String location) {
        return Response.seeOther(URI.create(location)).build();
    }

    /** The Referer's path and query when it points into this app, else the fallback. */
    public String safeReferer(String fallback) {
        String referer = headers.getHeaderString("Referer");
        if (referer == null) {
            return fallback;
        }
        try {
            URI uri = URI.create(referer);
            String path = uri.getRawPath();
            if (path == null || !path.startsWith("/") || path.startsWith("//")) {
                return fallback;
            }
            return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    public LocalDate dateOrToday(String value) {
        if (value == null || value.isBlank()) {
            return time.today();
        }
        try {
            return LocalDate.parse(value);
        } catch (RuntimeException e) {
            throw new BusinessException("error_invalid_date");
        }
    }

    public static AppUser activeUser(Long id) {
        AppUser user = id == null ? null : AppUser.findById(id);
        if (user == null || !user.active) {
            throw new BusinessException("error_not_found");
        }
        return user;
    }
}
