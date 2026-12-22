package org.vboxfx.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;

class NatRulesTest
{
    @Test
    void parsesMainsRuleStrings()
    {
        /* As NATNetwork::i_getPortForwardRulesFromMap writes them; a name may hold a ':'. */
        assertEquals(List.of(new MachineSettings.PortForward("ssh", "TCP", "", 2222, "10.0.2.15", 22),
                             new MachineSettings.PortForward("a:b", "UDP", "127.0.0.1", 53, "10.0.2.4", 5353),
                             new MachineSettings.PortForward("v6", "TCP", "::1", 8080, "fd17:625c:f037:2::5", 80)),
                     VBoxClient.natRules(List.of("ssh:tcp:[]:2222:[10.0.2.15]:22",
                                                 "a:b:udp:[127.0.0.1]:53:[10.0.2.4]:5353",
                                                 "v6:tcp:[::1]:8080:[fd17:625c:f037:2::5]:80",
                                                 "broken")));
    }

    @Test
    void derivesTheIPv6PrefixAsMainDoes()
    {
        assertEquals("fd17:625c:f037:2::/64", NatNetworkInfo.derivedIPv6Prefix("10.0.2.0/24"));
        assertEquals("fd17:625c:f037:dead::/64", NatNetworkInfo.derivedIPv6Prefix("10.222.173.0/24"));
        assertEquals("fd17:625c:f037::/64", NatNetworkInfo.derivedIPv6Prefix("10.0.0.0/16"));
        assertEquals("", NatNetworkInfo.derivedIPv6Prefix("10.0.2/24"));
        assertEquals("", NatNetworkInfo.derivedIPv6Prefix("10.300.2.0/24"));
    }
}
