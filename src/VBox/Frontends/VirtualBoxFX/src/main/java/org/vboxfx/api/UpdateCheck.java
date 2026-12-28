package org.vboxfx.api;

/**
 * What the host update agent found (IHostUpdateAgent after checkFor()):
 * its state, Available or NotAvailable when the check worked, and for an
 * available one its version and download link, which Main has checked to
 * be an http or https URL of printable characters.
 */
public record UpdateCheck(String state, String version, String downloadUrl)
{
    public boolean available()
    {
        return state.equals("Available");
    }
}
