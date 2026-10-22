package de.rabauer.familyboard.web;

import java.net.URI;

import de.rabauer.familyboard.security.DevAuthMechanism;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import io.quarkus.security.Authenticated;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.NewCookie;
import jakarta.ws.rs.core.Response;

/** Login callback, logout and the logged-out page. */
@Path("/")
public class AuthResource {

    /** Session cookies of quarkus-oidc (the session can be split into chunks) and of the dev login. */
    private static final String[] COOKIES = {"q_session", "q_session_chunk_1", "q_session_chunk_2", "q_session_chunk_3",
        "q_session_at", "q_session_rt", DevAuthMechanism.COOKIE};

    @Inject
    Template bye;

    /** Google redirects here after login; quarkus-oidc completes the code flow before this runs. */
    @GET
    @Path("login/callback")
    @Authenticated
    public Response callback() {
        return Views.redirect("/board");
    }

    @GET
    @Path("logout")
    public Response logout() {
        Response.ResponseBuilder response = Response.seeOther(URI.create("/bye"));
        for (String name : COOKIES) {
            response.cookie(new NewCookie.Builder(name).value("").path("/").maxAge(0).build());
        }
        return response.build();
    }

    @GET
    @Path("bye")
    public TemplateInstance bye() {
        return bye.instance();
    }
}
