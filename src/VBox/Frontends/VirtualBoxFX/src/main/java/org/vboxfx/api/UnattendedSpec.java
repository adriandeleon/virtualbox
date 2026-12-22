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
                             boolean avoidUpdates)
{
    /** Main's defaults for the further options. */
    public UnattendedSpec(String user, String password, String hostname, String productKey, boolean installAdditions,
                          String additionsIso, long imageIndex, boolean headless)
    {
        this(user, password, hostname, productKey, installAdditions, additionsIso, imageIndex, headless, "", "", "",
             "", "", "", false, false);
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
             + ", avoidUpdates=" + avoidUpdates + "]";
    }
}
