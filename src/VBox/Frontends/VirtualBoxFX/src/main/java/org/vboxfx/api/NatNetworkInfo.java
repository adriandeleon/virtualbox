package org.vboxfx.api;

import java.util.List;

/**
 * A NAT network: its name, IPv4 prefix (e.g. 10.0.2.0/24) and whether it
 * runs a DHCP server. With ipv6 the machines also get addresses in
 * ipv6Prefix (a /64; Main derives one from the IPv4 prefix when it is
 * empty), and with advertiseDefaultRoute the network offers itself as their
 * default IPv6 route. rules4 and rules6 are its port-forwarding rules; on a
 * NAT network each names the guest's address.
 */
public record NatNetworkInfo(String name, String cidr, String gateway, boolean enabled, boolean dhcp,
                             boolean ipv6, String ipv6Prefix, boolean advertiseDefaultRoute,
                             List<MachineSettings.PortForward> rules4, List<MachineSettings.PortForward> rules6)
{
    public NatNetworkInfo
    {
        rules4 = List.copyOf(rules4);
        rules6 = List.copyOf(rules6);
    }

    /** IPv4 only, with no rules. */
    public NatNetworkInfo(String name, String cidr, String gateway, boolean enabled, boolean dhcp)
    {
        this(name, cidr, gateway, enabled, dhcp, false, "", false, List.of(), List.of());
    }

    /**
     * The IPv6 prefix Main gives a NAT network (NATNetwork::i_recalculateIPv6Prefix):
     * fd17:625c:f037:XXYY::/64, XX and YY the IPv4 prefix's middle bytes, so
     * fd17:625c:f037:dead::/64 for 10.222.173.0/24. Main works it out only
     * when the network is made, from its first prefix (10.0.2.0/24), so FX
     * works it out itself from the one chosen. Empty if cidr is not valid.
     */
    public static String derivedIPv6Prefix(String cidr)
    {
        String[] parts = cidr.strip().split("/", -1);
        String[] bytes = parts.length == 2 ? parts[0].split("\\.", -1) : new String[0];
        if (bytes.length != 4)
            return "";
        int group;
        try
        {
            int b1 = Integer.parseInt(bytes[1]);
            int b2 = Integer.parseInt(bytes[2]);
            if (b1 < 0 || b1 > 255 || b2 < 0 || b2 > 255)
                return "";
            group = b1 << 8 | b2;
        }
        catch (NumberFormatException e)
        {
            return "";
        }
        return group == 0 ? "fd17:625c:f037::/64" : "fd17:625c:f037:" + Integer.toHexString(group) + "::/64";
    }
}
