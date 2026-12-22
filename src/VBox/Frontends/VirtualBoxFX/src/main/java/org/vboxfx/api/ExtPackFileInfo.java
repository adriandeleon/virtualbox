package org.vboxfx.api;

/**
 * An extension pack file opened for installing (IExtPackFile).
 *
 * @param id          what VBoxClient keeps the open file by until it is installed or forgotten; 0 when
 *                    the file is not usable and nothing was kept
 * @param license     the text to accept first, when showLicense; else ""
 * @param licenseHtml whether license is the pack's HTML license, as it has no plain text one
 * @param installed   the installed pack of the same name (Main compares names ignoring case), or null
 */
public record ExtPackFileInfo(long id, String path, String name, String version, long revision, String edition,
                              String description, boolean usable, String whyUnusable, boolean showLicense,
                              String license, boolean licenseHtml, ExtPackInfo installed) {}
