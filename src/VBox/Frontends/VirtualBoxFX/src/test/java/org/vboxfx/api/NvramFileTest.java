package org.vboxfx.api;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NvramFileTest
{
    private static final int ADDED = 0x3f, DELETED = 0x3d;

    private final ByteBuffer store = ByteBuffer.allocate(4096).order(ByteOrder.LITTLE_ENDIAN);

    NvramFileTest()
    {
        Arrays.fill(store.array(), (byte) 0xff); /* As erased flash. */
        store.putInt(40, 0x4856465f).putShort(48, (short) 72).position(72 + 28);
    }

    private NvramFileTest with(String name, int state, int... data)
    {
        byte[] n = (name + "\0").getBytes(StandardCharsets.UTF_16LE);
        int at = store.position();
        store.putShort((short) 0x55aa).put((byte) state).position(at + 36);
        store.putInt(n.length).putInt(data.length).position(at + 60);
        store.put(n);
        for (int b : data)
            store.put((byte) b);
        store.position(store.position() + 3 & ~3);
        return this;
    }

    private boolean on() { return NvramFile.secureBoot(store.array()); }

    @Test
    void needsAPlatformKeyAndNoOverride()
    {
        assertFalse(on(), "empty store");
        assertFalse(with("SecureBootEnable", ADDED, 1).on(), "no platform key");
        assertTrue(with("PK", ADDED, 1, 2, 3).on());
        assertTrue(new NvramFileTest().with("PK", ADDED, 1).on(), "on unless it says otherwise");
        assertFalse(new NvramFileTest().with("PK", ADDED, 1).with("SecureBootEnable", ADDED, 0).on());
    }

    @Test
    void skipsDeletedVariables()
    {
        assertFalse(with("PK", DELETED, 1).on());
        assertTrue(new NvramFileTest().with("PK", ADDED, 1).with("SecureBootEnable", DELETED, 0)
                                      .with("SecureBootEnable", ADDED, 1).on());
    }

    @Test
    void readsTheStoreInATarFile()
    {
        with("PK", ADDED, 1);
        ByteBuffer tar = ByteBuffer.allocate(512 * 24);
        entry(tar, "tpm/permall", new byte[700]);
        assertFalse(NvramFile.secureBoot(tar.array()), "no variable store in it");
        entry(tar, "efi/nvram", store.array());
        assertTrue(NvramFile.secureBoot(tar.array()));
    }

    private static void entry(ByteBuffer tar, String name, byte[] data)
    {
        int at = tar.position();
        tar.put(at, name.getBytes(StandardCharsets.US_ASCII));
        tar.put(at + 124, String.format("%011o", data.length).getBytes(StandardCharsets.US_ASCII));
        tar.put(at + 512, data).position(at + 512 + Math.ceilDiv(data.length, 512) * 512);
    }

    @Test
    void anythingElseIsOff()
    {
        with("PK", ADDED, 1);
        store.putInt(72 + 28 + 40, Integer.MAX_VALUE);
        assertFalse(on(), "a size past the end");
        store.putInt(72 + 28 + 40, -5);
        assertFalse(on(), "a negative size");
        assertFalse(NvramFile.secureBoot(new byte[0]));
        assertFalse(NvramFile.secureBoot("not a store, but long enough to look for its signature".getBytes(
                StandardCharsets.US_ASCII)));
        assertFalse(NvramFile.secureBoot(Path.of("/nonexistent/x.nvram")));
    }
}
