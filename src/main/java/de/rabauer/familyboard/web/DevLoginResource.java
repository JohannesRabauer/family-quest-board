package de.rabauer.familyboard.web;

import org.jboss.resteasy.reactive.RestForm;

import de.rabauer.familyboard.model.AppUser;
import de.rabauer.familyboard.security.DevAuthMechanism;
import io.quarkus.arc.profile.IfBuildProfile;
import io.quarkus.qute.Template;
import io.quarkus.qute.TemplateInstance;
import jakarta.inject.Inject;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.NewCookie;
import jakarta.ws.rs.core.Response;

/** Pick-a-user login page for local development; not part of production builds. */
@Path("/dev/login")
@IfBuildProfile(anyOf = {"dev", "test"})
public class DevLoginResource {

    @Inject
    Template devLogin;

    @GET
    public TemplateInstance page() {
        return devLogin.data("users", AppUser.listActive());
    }

    @POST
    public Response login(@RestForm String email) {
        return Response.seeOther(java.net.URI.create("/board"))
                .cookie(new NewCookie.Builder(DevAuthMechanism.COOKIE).value(email).path("/").httpOnly(true).build())
                .build();
    }
}
