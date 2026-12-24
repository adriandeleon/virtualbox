package org.vboxfx.api;

/**
 * A disk image, or a drive of the host, that can be put into a machine's drive.
 *
 * @param size   a hard disk's size as the guest sees it, an image's file size;
 *               0 for a drive of the host
 * @param format the image's format ("VDI", "VMDK", "RAW", ...), "" for a drive
 */
public record MediumChoice(String location, String name, boolean hostDrive, long size, String format)
{
    /** Without a size or format: a drive of the host. */
    public MediumChoice(String location, String name, boolean hostDrive)
    {
        this(location, name, hostDrive, 0, "");
    }
}
