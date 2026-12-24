package org.vboxfx.api;

/** What happens to network adapter MAC addresses when a machine is cloned, exported or imported. */
public enum MacPolicy
{
    /** New MAC addresses for every adapter (the default: copies can then share a network). */
    NEW("Generate new MAC addresses"),
    /** Keep only NAT adapters' addresses. */
    KEEP_NAT("Keep NAT adapters' MAC addresses"),
    /** Keep every adapter's address. */
    KEEP_ALL("Keep all MAC addresses");

    private final String text;

    MacPolicy(String text)
    {
        this.text = text;
    }

    @Override
    public String toString()
    {
        return text;
    }
}
