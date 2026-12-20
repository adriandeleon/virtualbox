package org.vboxfx.api;

import java.util.Map;

/**
 * What the Details tab shows of a machine. settings has no temporary shared
 * folders, and its secureBoot is always false (see VBoxClient).
 *
 * @param osType      the guest OS type's description
 * @param paravirt    the ParavirtProvider in use, where the setting may be Default
 * @param audioDriver the host's AudioDriverType
 * @param media       the attached media by location
 */
public record MachineDetails(MachineSettings settings, String osType, String paravirt, String audioDriver,
                             Map<String, Medium> media)
{
    /**
     * An attached medium. baseName and type (a MediumType name) are those of
     * the base image, which differs after a snapshot; bytes is the size the
     * guest sees.
     */
    public record Medium(String baseName, String type, long bytes, boolean hostDrive, boolean inaccessible) {}
}
