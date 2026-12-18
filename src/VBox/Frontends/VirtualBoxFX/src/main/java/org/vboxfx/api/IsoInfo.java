package org.vboxfx.api;

import java.util.List;

/**
 * What VBoxSVC found on an installer ISO (IUnattended::detectIsoOS), and the
 * defaults it would use for an unattended installation from it.
 *
 * @param osTypeId        detected guest OS type, or blank if not recognised
 * @param imageNames      editions on a Windows ISO, matching imageIndices
 * @param supported       whether VirtualBox can install this OS unattended
 * @param problem         why detection failed, or blank
 */
public record IsoInfo(String path,
                      String osTypeId,
                      String osVersion,
                      String osFlavor,
                      String osLanguages,
                      List<String> imageNames,
                      List<Long> imageIndices,
                      boolean supported,
                      boolean productKeyRequired,
                      String defaultUser,
                      String defaultAdditionsIso,
                      String problem)
{
    public boolean recognised()
    {
        return !osTypeId.isBlank();
    }
}
