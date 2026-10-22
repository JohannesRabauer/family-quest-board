package de.rabauer.familyboard.web;

import java.util.Locale;

import org.jboss.resteasy.reactive.server.ServerExceptionMapper;

import de.rabauer.familyboard.i18n.Messages;
import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.security.RoleAugmentor;
import de.rabauer.familyboard.service.BusinessException;
import io.quarkus.qute.Template;
import io.quarkus.security.ForbiddenException;
import io.quarkus.security.identity.SecurityIdentity;
import jakarta.inject.Inject;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;

/** Friendly pages for rule violations and for logins that are not on the allow-list. */
public class ErrorMappers {

    @Inject
    Template error;

    @Inject
    Template notAllowed;

    @Inject
    SecurityIdentity identity;

    @ServerExceptionMapper
    public Response business(BusinessException e, HttpHeaders headers) {
        Locale locale = locale();
        if (headers.getHeaderString("HX-Request") != null || accepts(headers, MediaType.APPLICATION_JSON)) {
            return Response.status(422).type(MediaType.TEXT_PLAIN_TYPE.withCharset("UTF-8"))
                    .entity(Messages.text(e.key(), locale)).build();
        }
        return Response.status(422).type(MediaType.TEXT_HTML_TYPE.withCharset("UTF-8"))
                .entity(error.data("text", Messages.text(e.key(), locale)).setLocale(locale).render()).build();
    }

    @ServerExceptionMapper
    public Response forbidden(ForbiddenException e) {
        String email = identity.isAnonymous() ? null : RoleAugmentor.emailOf(identity.getPrincipal());
        return Response.status(403).type(MediaType.TEXT_HTML_TYPE.withCharset("UTF-8"))
                .entity(notAllowed.data("email", email == null ? "" : email).setLocale(Locale.GERMAN).render()).build();
    }

    private Locale locale() {
        if (identity.isAnonymous()) {
            return Locale.GERMAN;
        }
        String email = RoleAugmentor.emailOf(identity.getPrincipal());
        return email == null ? Locale.GERMAN
                : AppUser.findByEmail(email).map(AppUser::javaLocale).orElse(Locale.GERMAN);
    }

    private static boolean accepts(HttpHeaders headers, String type) {
        String accept = headers.getHeaderString("Accept");
        return accept != null && accept.contains(type) && !accept.contains("text/html");
    }
}
