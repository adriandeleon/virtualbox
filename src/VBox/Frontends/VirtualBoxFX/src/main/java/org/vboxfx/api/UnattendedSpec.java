package org.vboxfx.api;

/**
 * The unattended installation options of the New VM dialog, set on
 * IUnattended before prepare(). For the further options "" leaves Main's
 * default: the user name for the full name, the host's locale, country and
 * time zone, no proxy and no command.
 *
 * @param hostname         fully qualified: name and domain, as Main requires
 * @param productKey       blank for none
 * @param additionsIso     Guest Additions ISO; used only with installAdditions
 * @param imageIndex       Windows edition, or 0 to keep VirtualBox's choice
 * @param headless         start the machine without a window
 * @param locale           such as en_US
 * @param country          two capitals, such as US
 * @param timeZone         a name IPRT knows, such as Europe/Berlin
 * @param proxy            such as http://proxy.example.com:3128
 * @param postInstallCommand a command the installation runs at its end
 * @param minimal          the "minimal" package selection, where the installer has one
 * @param avoidUpdates     install no updates over the network, where the installer can
 * @param language         Windows Setup's language, one the ISO has, such as de-DE
 * @param kernelParameters added to VirtualBox's own kernel parameters for the installer
 */
public record UnattendedSpec(String user,
                             String password,
                             String hostname,
                             String productKey,
                             boolean installAdditions,
                             String additionsIso,
                             long imageIndex,
                             boolean headless,
                             String fullName,
                             String locale,
                             String country,
                             String timeZone,
                             String proxy,
                             String postInstallCommand,
                             boolean minimal,
                             boolean avoidUpdates,
                             String language,
                             String kernelParameters)
{
    /** Main's defaults for the further options. */
    public UnattendedSpec(String user, String password, String hostname, String productKey, boolean installAdditions,
                          String additionsIso, long imageIndex, boolean headless)
    {
        this(user, password, hostname, productKey, installAdditions, additionsIso, imageIndex, headless, "", "", "",
             "", "", "", false, false, "", "");
    }

    /**
     * The kernel parameters for the installer: Main's own, which load its
     * answer file, then extra. Debian's end in "--", after which the
     * installer copies parameters into the installed system, so extra goes
     * before it and applies to the installer only. Main appends the result
     * to the boot menu's line, so it keeps the leading space Main's have.
     */
    public static String installParameters(String defaults, String extra)
    {
        String e = extra.strip();
        if (e.isEmpty())
            return defaults;
        String d = defaults.stripTrailing();
        for (String end : new String[] {" ---", " --"})
            if (d.endsWith(end))
                return d.substring(0, d.length() - end.length()) + " " + e + end;
        return d + " " + e;
    }

    /** Keeps the password out of logs and error reports. */
    @Override
    public String toString()
    {
        return "UnattendedSpec[user=" + user + ", password=***, hostname=" + hostname
             + ", productKey=" + (productKey.isBlank() ? "" : "***") + ", installAdditions=" + installAdditions
             + ", additionsIso=" + additionsIso + ", imageIndex=" + imageIndex + ", headless=" + headless
             + ", fullName=" + fullName + ", locale=" + locale + ", country=" + country + ", timeZone=" + timeZone
             + ", proxy=" + proxy + ", postInstallCommand=" + postInstallCommand + ", minimal=" + minimal
             + ", avoidUpdates=" + avoidUpdates + ", language=" + language + ", kernelParameters=" + kernelParameters
             + "]";
    }
}
