package org.vboxfx.api;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ScreenImageTest
{
    @Test
    void fitsKeepingProportions()
    {
        assertEquals(new ScreenImage.Size(256, 144), ScreenImage.fit(1920, 1080, 256, 160));
        assertEquals(new ScreenImage.Size(213, 160), ScreenImage.fit(1024, 768, 256, 160));
        assertEquals(new ScreenImage.Size(90, 160), ScreenImage.fit(1080, 1920, 256, 160));
        assertEquals(new ScreenImage.Size(256, 142), ScreenImage.fit(180, 100, 256, 160));
        assertEquals(new ScreenImage.Size(256, 1), ScreenImage.fit(16384, 1, 256, 160));
    }
}
