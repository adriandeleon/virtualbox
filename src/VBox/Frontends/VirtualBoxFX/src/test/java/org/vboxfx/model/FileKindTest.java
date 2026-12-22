package org.vboxfx.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class FileKindTest
{
    @Test
    void goesByTheExtension()
    {
        assertEquals(FileKind.MACHINE, FileKind.of("/vms/Debian 13/Debian 13.vbox"));
        assertEquals(FileKind.MACHINE, FileKind.of("/vms/old.xml"));
        assertEquals(FileKind.APPLIANCE, FileKind.of("/tmp/a.OVA"));
        assertEquals(FileKind.APPLIANCE, FileKind.of("a.ovf"));
        assertEquals(FileKind.EXTENSION_PACK, FileKind.of("Oracle_VirtualBox_Extension_Pack-7.2.0.vbox-extpack"));
        assertEquals(FileKind.ISO, FileKind.of("debian.iso"));
        /* The backup Main keeps beside a machine's settings is not a machine. */
        assertEquals(FileKind.OTHER, FileKind.of("/vms/a/a.vbox-prev"));
        assertEquals(FileKind.OTHER, FileKind.of("/tmp/vbox"));
        assertEquals(FileKind.OTHER, FileKind.of("/tmp/disk.vdi"));
    }
}
