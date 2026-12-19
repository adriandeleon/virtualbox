package org.vboxfx.api;

/** A NAT network: its name, IPv4 prefix (e.g. 10.0.2.0/24) and whether it runs a DHCP server. */
public record NatNetworkInfo(String name, String cidr, String gateway, boolean enabled, boolean dhcp) {}
