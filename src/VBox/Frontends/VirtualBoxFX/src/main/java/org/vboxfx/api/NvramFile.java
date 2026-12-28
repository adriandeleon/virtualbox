package org.vboxfx.api;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Reads whether secure boot is on from a machine's NVRAM file. Main tells it
 * only for a locked machine: outside a session its INvramStore keeps the file
 * it loaded first (see IUefiVariableStore::getSecureBootEnabled, which this
 * follows, and README.md).
 */
final class NvramFile
{
    /** As NvramStore::i_loadStore limits it. */
    private static final long MAX_SIZE = 1 << 20;
    private static final int TAR_BLOCK = 512;
    /** The variable store's place in a tar file; a file from before VirtualBox 7.0 is the store itself. */
    private static final String STORE = "efi/nvram";
    private static final int VOLUME_SIGNATURE = 0x4856465f; /* _FVH */
    private static final int STORE_HEADER = 28;
    private static final int VARIABLE_HEADER = 60;
    private static final int VARIABLE_START = 0x55aa;
    private static final int VARIABLE_ADDED = 0x3f;

    private NvramFile() {}

    /** False also when there is no such file yet, or it cannot be read (an encrypted machine's, say). */
    static boolean secureBoot(Path file)
    {
        try
        {
            return Files.isRegularFile(file) && Files.size(file) <= MAX_SIZE && secureBoot(Files.readAllBytes(file));
        }
        catch (IOException e)
        {
            return false;
        }
    }

    /** Secure boot needs a platform key, and then is on unless SecureBootEnable says otherwise. */
    static boolean secureBoot(byte[] file)
    {
        try
        {
            Map<String, byte[]> variables = variables(store(file));
            byte[] enabled = variables.get("SecureBootEnable");
            return variables.containsKey("PK") && (enabled == null || enabled.length == 1 && enabled[0] != 0);
        }
        catch (IllegalArgumentException | IndexOutOfBoundsException e)
        {
            return false; /* Not a store, or a damaged one. */
        }
    }

    private static ByteBuffer store(byte[] file)
    {
        ByteBuffer all = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN);
        if (all.getInt(40) == VOLUME_SIGNATURE)
            return all;
        for (int at = 0; at + TAR_BLOCK <= file.length && file[at] != 0; )
        {
            int size = Integer.parseInt(text(file, at + 124, 12).strip(), 8);
            if (text(file, at, 100).equals(STORE))
                return all.slice(at + TAR_BLOCK, size).order(ByteOrder.LITTLE_ENDIAN);
            at += TAR_BLOCK + Math.ceilDiv(size, TAR_BLOCK) * TAR_BLOCK;
        }
        throw new IllegalArgumentException("no variable store");
    }

    /** The zero terminated text in a tar header's field. */
    private static String text(byte[] file, int at, int length)
    {
        String s = new String(file, at, length, StandardCharsets.US_ASCII);
        int end = s.indexOf(0);
        return end < 0 ? s : s.substring(0, end);
    }

    /** The variables in use: a firmware volume holds the store, which lists them one after another. */
    private static Map<String, byte[]> variables(ByteBuffer volume)
    {
        if (volume.getInt(40) != VOLUME_SIGNATURE)
            throw new IllegalArgumentException("no firmware volume");
        Map<String, byte[]> out = new HashMap<>();
        int at = Short.toUnsignedInt(volume.getShort(48)) + STORE_HEADER;
        while (at + VARIABLE_HEADER <= volume.capacity()
               && Short.toUnsignedInt(volume.getShort(at)) == VARIABLE_START)
        {
            int state = Byte.toUnsignedInt(volume.get(at + 2));
            byte[] name = bytes(volume, at + VARIABLE_HEADER, volume.getInt(at + 36));
            byte[] data = bytes(volume, at + VARIABLE_HEADER + name.length, volume.getInt(at + 40));
            if (state == VARIABLE_ADDED && name.length >= 2)
                out.put(new String(name, 0, name.length - 2, StandardCharsets.UTF_16LE), data);
            at = at + VARIABLE_HEADER + name.length + data.length + 3 & ~3;
        }
        return out;
    }

    private static byte[] bytes(ByteBuffer from, int at, int length)
    {
        Objects.checkFromIndexSize(at, length, from.capacity());
        byte[] out = new byte[length];
        from.get(at, out);
        return out;
    }
}
