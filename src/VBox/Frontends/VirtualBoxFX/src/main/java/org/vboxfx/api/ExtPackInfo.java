package org.vboxfx.api;

/** An installed extension pack. */
public record ExtPackInfo(String name, String version, long revision, String edition, String description,
                          boolean usable, String whyUnusable) {}
