package org.vboxfx.api;

/**
 * A picture of a machine's screen: either bgra (4 bytes a pixel, opaque) or
 * png is set. A plain class, as a record would compare the arrays' identity.
 */
public final class ScreenImage
{
    public record Size(int width, int height) {}

    private final int width;
    private final int height;
    private final byte[] bgra;
    private final byte[] png;

    ScreenImage(int width, int height, byte[] bgra, byte[] png)
    {
        this.width = width;
        this.height = height;
        this.bgra = bgra;
        this.png = png;
    }

    public int width() { return width; }
    public int height() { return height; }
    /** The pixels, or null when there is a PNG. */
    public byte[] bgra() { return bgra; }
    /** The PNG file, or null when there are pixels. */
    public byte[] png() { return png; }

    /** The largest size with width:height's proportions in maxWidth x maxHeight, at least 1 x 1. */
    public static Size fit(long width, long height, int maxWidth, int maxHeight)
    {
        double scale = Math.min(maxWidth / (double) width, maxHeight / (double) height);
        return new Size(Math.max(1, (int) Math.round(width * scale)), Math.max(1, (int) Math.round(height * scale)));
    }
}
