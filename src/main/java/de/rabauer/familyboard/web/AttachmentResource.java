package de.rabauer.familyboard.web;

import java.nio.file.Files;

import org.jboss.resteasy.reactive.RestPath;

import de.rabauer.familyboard.model.TaskAttachment;
import de.rabauer.familyboard.security.Roles;
import de.rabauer.familyboard.service.AttachmentService;
import de.rabauer.familyboard.service.BusinessException;
import jakarta.annotation.security.RolesAllowed;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.core.Response;

/** Photos on tasks, for everyone in the family to look at (uploads go to {@link TaskResource#upload}). */
@Path("/")
@RolesAllowed({Roles.PARENT, Roles.CHILD})
public class AttachmentResource {

    @Inject
    AttachmentService attachments;

    @Inject
    Views views;

    @GET
    @Path("photos/{id}")
    @Transactional
    public Response photo(@RestPath long id) {
        return send(attachments.find(id), false);
    }

    @GET
    @Path("photos/{id}/thumb")
    @Transactional
    public Response thumb(@RestPath long id) {
        return send(attachments.find(id), true);
    }

    @POST
    @Path("photos/{id}/delete")
    public Response delete(@RestPath long id) {
        long taskId = attachments.delete(id, views.me()).id;
        return views.done("/tasks/" + taskId + "#photos");
    }

    /** A photo never changes under its id, so browsers may keep it. */
    private Response send(TaskAttachment attachment, boolean thumb) {
        java.nio.file.Path file = attachments.file(attachment, thumb);
        if (!Files.isRegularFile(file)) {
            throw new BusinessException("error_not_found");
        }
        String type = thumb && attachment.thumbName != null ? "image/jpeg" : attachment.contentType;
        return Response.ok(file.toFile(), type)
                .header("Cache-Control", "private, max-age=31536000, immutable")
                .header("Content-Disposition", "inline")
                .build();
    }
}
