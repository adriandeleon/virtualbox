package org.vboxfx.model;

/**
 * What installing an extension pack file means next to the installed pack of its name, as the Qt
 * manager asks it (UIExtension::install, UINotificationQuestion::confirmReplaceExtensionPack): the
 * versions are compared as "7.2.0r123" plus the edition, with IPRT's version comparison.
 */
public enum ExtPackChoice
{
    INSTALL("Install"), UPGRADE("Upgrade"), DOWNGRADE("Downgrade"), REINSTALL("Reinstall");

    private final String verb;

    ExtPackChoice(String verb)
    {
        this.verb = verb;
    }

    /** The question's button: Install, Upgrade, Downgrade or Reinstall. */
    public String verb()
    {
        return verb;
    }

    /** "7.2.0r123", with the edition after it when there is one, as Qt shows a pack's version. */
    public static String fullVersion(String version, long revision, String edition)
    {
        return version + "r" + revision + (edition == null ? "" : edition);
    }

    /** installedVersion is null when no pack of that name is installed. */
    public static ExtPackChoice of(String fileVersion, String installedVersion)
    {
        if (installedVersion == null)
            return INSTALL;
        int c = VersionCompare.compare(fileVersion, installedVersion);
        return c > 0 ? UPGRADE : c < 0 ? DOWNGRADE : REINSTALL;
    }
}
