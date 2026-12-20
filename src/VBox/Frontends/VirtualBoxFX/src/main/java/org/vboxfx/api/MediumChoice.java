package org.vboxfx.api;

/** A disk image, or a drive of the host, that can be put into a machine's drive. */
public record MediumChoice(String location, String name, boolean hostDrive) {}
