package org.vboxfx.ui;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.util.Duration;

/**
 * Development aid behind -Dvboxfx.snapshot=PREFIX: renders the main screens to
 * PREFIX-main.png, -snapshots.png, -activity.png and -newvm.png, then exits.
 * The activity capture powers off the selected machine when it is not
 * running, which fails harmlessly and shows the failure path. Not for users.
 */
public final class DevCapture
{
    private DevCapture() {}

    public static void run(ManagerView view, String prefix, long firstDelayMs)
    {
        Scene scene = view.getScene();
        List<Runnable> steps = new ArrayList<>();
        steps.add(() -> write(scene, prefix + "-main.png"));
        steps.add(() -> view.selectTab(1));
        steps.add(() -> write(scene, prefix + "-snapshots.png"));
        steps.add(() ->
        {
            view.selectTab(0);
            if (view.canDemoFailure())
                view.powerOffSelectedUnchecked();
        });
        steps.add(() -> write(scene, prefix + "-activity.png"));
        steps.add(() -> view.prepareNewVmDialog().thenAccept(dialog ->
        {
            dialog.show();
            pause(900, () ->
            {
                write(dialog.getDialogPane().getScene(), prefix + "-newvm.png");
                dialog.close();
            });
        }));
        steps.add(Platform::exit);

        pause(firstDelayMs, () -> next(steps, 0));
    }

    private static void next(List<Runnable> steps, int i)
    {
        if (i >= steps.size())
            return;
        steps.get(i).run();
        /* The New VM step finishes asynchronously; give it room before exiting. */
        pause(i == steps.size() - 2 ? 2500 : 1200, () -> next(steps, i + 1));
    }

    private static void pause(long ms, Runnable then)
    {
        PauseTransition p = new PauseTransition(Duration.millis(ms));
        p.setOnFinished(e -> then.run());
        p.play();
    }

    private static void write(Scene scene, String path)
    {
        WritableImage image = scene.snapshot(null);
        int w = (int) image.getWidth();
        int h = (int) image.getHeight();
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        PixelReader reader = image.getPixelReader();
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                out.setRGB(x, y, reader.getArgb(x, y));
        try
        {
            ImageIO.write(out, "png", new File(path));
            System.out.println("snapshot written to " + path);
        }
        catch (Exception e)
        {
            System.err.println("snapshot failed: " + e);
        }
    }
}
