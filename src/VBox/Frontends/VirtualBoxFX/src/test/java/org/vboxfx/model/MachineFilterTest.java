package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class MachineFilterTest
{
    @Test
    void everyWordMustMatchSomeField()
    {
        List<String> lab = List.of("/Lab/Linux");
        assertTrue(new MachineFilter("").isEmpty());
        assertTrue(new MachineFilter("   ").isEmpty());
        assertTrue(new MachineFilter("debian").matches("Debian 13", "Debian13_64", "Powered Off", lab));
        assertTrue(new MachineFilter("LAB powered").matches("web", "Ubuntu_64", "Powered Off", lab));
        assertTrue(new MachineFilter("windows11").matches("desk", "Windows11_64", "Running", List.of("/")));
        assertTrue(new MachineFilter("windows11 64").matches("desk", "Windows11_64", "Running", List.of("/")));
        assertFalse(new MachineFilter("debian running").matches("Debian 13", "Debian13_64", "Powered Off", lab));
        assertFalse(new MachineFilter("lab").matches("web", "Ubuntu_64", "Saved", List.of("/")));
    }
}
