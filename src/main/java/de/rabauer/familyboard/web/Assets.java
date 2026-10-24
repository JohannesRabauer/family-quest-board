package de.rabauer.familyboard.web;

import io.quarkus.qute.TemplateGlobal;

/**
 * Quarkus serves static files with a day-long immutable cache, so templates add this version to
 * CSS and JS URLs ({@code ?v={assetVersion}}). It changes with every start, i.e. with every deploy.
 */
@TemplateGlobal
public class Assets {

    static final String assetVersion = Long.toString(System.currentTimeMillis(), 36);
}
