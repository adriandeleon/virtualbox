package org.vboxfx.api;

/**
 * The guest has locked a drive, so its disc cannot be changed unless it is
 * forced out. drive names the drive ("CONTROLLER@PORT.DEVICE"), for
 * VBoxClient.applySettings' force set.
 */
public final class MediumLockedException extends VBoxApiException
{
    private final String drive;

    MediumLockedException(String drive, String message, int resultCode, Throwable cause)
    {
        super(message, resultCode, cause);
        this.drive = drive;
    }

    public String drive() { return drive; }
}
