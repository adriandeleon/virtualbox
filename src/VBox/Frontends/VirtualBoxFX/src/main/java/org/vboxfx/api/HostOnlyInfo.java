package org.vboxfx.api;

/**
 * A host-only interface (vboxnetN) with its host-side IPv4 address and the
 * DHCP server VirtualBox runs on it, if any.
 */
public record HostOnlyInfo(String id, String name, String ipAddress, String networkMask, String status,
                           boolean dhcpEnabled, String dhcpServerIp, String dhcpLower, String dhcpUpper) {}
