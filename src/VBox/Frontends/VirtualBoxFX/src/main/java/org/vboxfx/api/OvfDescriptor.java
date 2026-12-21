package org.vboxfx.api;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads an appliance's OVF descriptor for what IAppliance does not tell:
 * which virtual systems carry VirtualBox's own settings (a vbox:Machine
 * element, written when VirtualBox exported the machine). Main imports
 * those from these settings and ignores some description entries, such as
 * the storage controllers' types.
 */
public final class OvfDescriptor
{
    /** The most of a descriptor read; Main's own limit is far below this. */
    static final int MAX_BYTES = 32 * 1024 * 1024;
    private static final Pattern SYSTEM = Pattern.compile("<(?:[A-Za-z_][\\w.-]*:)?VirtualSystem[\\s>/]");
    /** VirtualBox writes its settings as vbox:Machine; the OVF namespaces have no Machine element. */
    private static final Pattern VBOX_MACHINE = Pattern.compile("<vbox:Machine[\\s>/]");

    private OvfDescriptor() {}

    /**
     * The positions of the virtual systems with VirtualBox's settings, in
     * the order Main lists their descriptions; empty when the descriptor
     * cannot be read.
     */
    public static Set<Integer> virtualBoxSystems(Path appliance)
    {
        try
        {
            return virtualBoxSystems(read(appliance));
        }
        catch (IOException | RuntimeException e)
        {
            return Set.of();
        }
    }

    /** As above, for the descriptor's text. */
    static Set<Integer> virtualBoxSystems(String xml)
    {
        Set<Integer> found = new HashSet<>();
        Matcher m = SYSTEM.matcher(xml);
        int index = -1;
        int start = -1;
        while (m.find())
        {
            if (index >= 0 && VBOX_MACHINE.matcher(xml.substring(start, m.start())).find())
                found.add(index);
            index++;
            start = m.start();
        }
        if (index >= 0 && VBOX_MACHINE.matcher(xml.substring(start)).find())
            found.add(index);
        return Set.copyOf(found);
    }

    /** The descriptor: an .ovf file itself, or the first .ovf entry of an .ova (a tar archive). */
    static String read(Path appliance) throws IOException
    {
        if (!appliance.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".ova"))
        {
            if (Files.size(appliance) > MAX_BYTES)
                throw new IOException("descriptor too large");
            return Files.readString(appliance, StandardCharsets.UTF_8);
        }
        try (InputStream in = Files.newInputStream(appliance))
        {
            byte[] header = new byte[512];
            while (in.readNBytes(header, 0, 512) == 512)
            {
                String name = field(header, 0, 100);
                if (name.isEmpty())
                    break;
                long size = Long.parseLong(field(header, 124, 12).strip(), 8);
                long padded = (size + 511) / 512 * 512;
                if (name.toLowerCase(Locale.ROOT).endsWith(".ovf"))
                {
                    if (size > MAX_BYTES)
                        throw new IOException("descriptor too large");
                    byte[] data = in.readNBytes((int) size);
                    if (data.length != size)
                        throw new IOException("short archive");
                    return new String(data, StandardCharsets.UTF_8);
                }
                in.skipNBytes(padded);
            }
        }
        throw new IOException("no descriptor in the archive");
    }

    /** A NUL-terminated header field. */
    private static String field(byte[] header, int offset, int length)
    {
        int end = offset;
        while (end < offset + length && header[end] != 0)
            end++;
        return new String(header, offset, end - offset, StandardCharsets.US_ASCII);
    }
}
