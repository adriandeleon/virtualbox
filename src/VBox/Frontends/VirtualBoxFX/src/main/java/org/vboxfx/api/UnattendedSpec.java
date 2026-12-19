package org.vboxfx.api;

/**
 * The unattended installation options of the New VM dialog, set on
 * IUnattended before prepare().
 *
 * @param hostname         fully qualified: name and domain, as Main requires
 * @param productKey       blank for none
 * @param additionsIso     Guest Additions ISO; used only with installAdditions
 * @param imageIndex       Windows edition, or 0 to keep VirtualBox's choice
 * @param headless         start the machine without a window
 */
public record UnattendedSpec(String user,
                             String password,
                             String hostname,
                             String productKey,
                             boolean installAdditions,
                             String additionsIso,
                             long imageIndex,
                             boolean headless)
{
    /** Keeps the password out of logs and error reports. */
    @Override
    public String toString()
    {
        return "UnattendedSpec[user=" + user + ", password=***, hostname=" + hostname
             + ", productKey=" + (productKey.isBlank() ? "" : "***") + ", installAdditions=" + installAdditions
             + ", additionsIso=" + additionsIso + ", imageIndex=" + imageIndex + ", headless=" + headless + "]";
    }
}
