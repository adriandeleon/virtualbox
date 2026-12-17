package org.vboxfx.api;

/** A guest OS type as offered by IVirtualBox::guestOSTypes, with its recommended defaults. */
public record OsTypeInfo(String id,
                         String description,
                         String familyId,
                         String familyDescription,
                         String architecture,
                         long recommendedRamMb,
                         long recommendedCpus,
                         long recommendedHddBytes)
{
    @Override
    public String toString()
    {
        return description;
    }
}
