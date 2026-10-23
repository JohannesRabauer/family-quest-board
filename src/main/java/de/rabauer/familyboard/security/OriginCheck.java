package de.rabauer.familyboard.security;

import java.net.URI;
import java.util.Locale;
import java.util.Set;

import org.jboss.logging.Logger;
import org.jboss.resteasy.reactive.server.ServerRequestFilter;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.Response;

/**
 * CSRF protection on top of the SameSite=Lax login cookie: a state-changing request whose
 * {@code Origin} (or, without one, {@code Referer}) names another site is rejected. SameSite alone
 * would still let pages on other subdomains of the same domain post forms here.
 */
public class OriginCheck {

    private static final Logger LOG = Logger.getLogger(OriginCheck.class);
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    @ServerRequestFilter(preMatching = true)
    public Response check(ContainerRequestContext request) {
        if (SAFE_METHODS.contains(request.getMethod())) {
            return null;
        }
        String host = request.getHeaderString(HttpHeaders.HOST);
        String source = request.getHeaderString("Origin");
        if (source == null) {
            source = request.getHeaderString("Referer");
        }
        // Browsers always send Origin (or at least Referer) with form posts and fetch();
        // requests without either do not come from a page and carry no ambient session risk.
        if (source == null || host == null || sameHost(source, host)) {
            return null;
        }
        LOG.warnf("Blocked %s %s from foreign origin %s", request.getMethod(), request.getUriInfo().getPath(), source);
        return Response.status(Response.Status.FORBIDDEN).entity("Cross-site request blocked").build();
    }

    static boolean sameHost(String source, String host) {
        if ("null".equals(source)) {
            return false;
        }
        try {
            URI uri = URI.create(source);
            if (uri.getHost() == null) {
                return false;
            }
            String authority = uri.getHost().toLowerCase(Locale.ROOT)
                    + (uri.getPort() == -1 || isDefaultPort(uri) ? "" : ":" + uri.getPort());
            return authority.equals(normalize(host));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static boolean isDefaultPort(URI uri) {
        return ("https".equals(uri.getScheme()) && uri.getPort() == 443) || ("http".equals(uri.getScheme()) && uri.getPort() == 80);
    }

    private static String normalize(String host) {
        String h = host.trim().toLowerCase(Locale.ROOT);
        if (h.endsWith(":443") || h.endsWith(":80")) {
            h = h.substring(0, h.lastIndexOf(':'));
        }
        return h;
    }
}
