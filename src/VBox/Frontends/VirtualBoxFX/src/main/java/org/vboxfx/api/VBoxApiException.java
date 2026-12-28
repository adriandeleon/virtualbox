package org.vboxfx.api;

/** A Main API failure with the error text VBoxSVC reported, if any. */
public class VBoxApiException extends RuntimeException
{
    private final int resultCode;

    public VBoxApiException(String message, int resultCode, Throwable cause)
    {
        super(message, cause);
        this.resultCode = resultCode;
    }

    public int resultCode() { return resultCode; }
}
