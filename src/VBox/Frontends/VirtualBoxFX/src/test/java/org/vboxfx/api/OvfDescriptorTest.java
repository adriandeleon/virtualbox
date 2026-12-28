package org.vboxfx.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class OvfDescriptorTest
{
    private static final String TWO = """
            <Envelope ovf:version="1.0" xmlns:vbox="http://www.virtualbox.org/ovf/machine">
              <VirtualSystemCollection ovf:id="pair">
                <VirtualSystem ovf:id="Web">
                  <Info>A virtual machine</Info>
                  <vbox:Machine ovf:required="false" version="1.22-linux" uuid="{x}" name="Web"/>
                </VirtualSystem>
                <VirtualSystem ovf:id="Other">
                  <Info>From another tool</Info>
                  <MachineSection/>
                </VirtualSystem>
              </VirtualSystemCollection>
            </Envelope>
            """;

    @Test
    void findsTheSystemsWithVirtualBoxSettings()
    {
        assertEquals(Set.of(0), OvfDescriptor.virtualBoxSystems(TWO));
        assertEquals(Set.of(1), OvfDescriptor.virtualBoxSystems(TWO.replace("<vbox:Machine", "<vbox:Other")
                                                                   .replace("<MachineSection/>", "<vbox:Machine>")));
        assertEquals(Set.of(), OvfDescriptor.virtualBoxSystems("<Envelope/>"));
        /* A prefixed OVF namespace counts the same. */
        assertEquals(Set.of(0), OvfDescriptor.virtualBoxSystems("<ovf:VirtualSystem a='b'><vbox:Machine/>"
                                                                + "</ovf:VirtualSystem>"));
    }

    @Test
    void readsTheDescriptorOfAnOvfOrAnOva(@TempDir Path dir) throws Exception
    {
        Path ovf = Files.writeString(dir.resolve("a.ovf"), TWO);
        assertEquals(Set.of(0), OvfDescriptor.virtualBoxSystems(ovf));
        /* An OVA is a tar archive; VirtualBox puts the descriptor first, but any position will do. */
        ByteArrayOutputStream tar = new ByteArrayOutputStream();
        entry(tar, "a.mf", "SHA1 (a.ovf) = 0\n");
        entry(tar, "a.ovf", TWO);
        tar.write(new byte[1024]);
        Path ova = Files.write(dir.resolve("a.ova"), tar.toByteArray());
        assertEquals(TWO, OvfDescriptor.read(ova));
        assertEquals(Set.of(0), OvfDescriptor.virtualBoxSystems(ova));
        /* Something that is not an archive tells nothing. */
        assertEquals(Set.of(), OvfDescriptor.virtualBoxSystems(Files.writeString(dir.resolve("b.ova"), "junk")));
        assertEquals(Set.of(), OvfDescriptor.virtualBoxSystems(dir.resolve("missing.ova")));
    }

    private static void entry(ByteArrayOutputStream tar, String name, String text) throws Exception
    {
        byte[] data = text.getBytes(StandardCharsets.UTF_8);
        byte[] header = new byte[512];
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(n, 0, header, 0, n.length);
        byte[] size = String.format("%011o", data.length).getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(size, 0, header, 124, size.length);
        tar.write(header);
        tar.write(data);
        tar.write(new byte[(512 - data.length % 512) % 512]);
    }
}
