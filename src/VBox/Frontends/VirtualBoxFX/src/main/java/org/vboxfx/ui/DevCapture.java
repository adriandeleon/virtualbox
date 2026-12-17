package org.vboxfx.ui;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import javax.imageio.ImageIO;

import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.CheckMenuItem;
import javafx.scene.control.MenuBar;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.util.Duration;

/**
 * Development aid behind -Dvboxfx.snapshot=PREFIX: renders the main screens to
 * PREFIX-main.png, -snapshots.png, -activity.png and -newvm.png, then opens
 * the Machine menu, prints "vboxfx: menu open" and waits a few seconds, so a
 * screen grabber outside the app can capture the real window with its title
 * bar buttons and the open menu (scene snapshots show neither). Last it
 * toggles View > Menus in Title Bar, prints "vboxfx: switched", and toggles it
 * back (so the saved choice is unchanged), then exits. The activity capture powers off the selected machine when it is
 * not running, which fails harmlessly and shows the failure path. Not for users.
 */
public final class DevCapture
{
    private DevCapture() {}

    /** One step and how long to wait after it. */
    private record Step(Runnable action, long pauseMs) {}

    public static void run(ManagerView view, String prefix, long firstDelayMs)
    {
        Scene scene = view.getScene();
        List<Step> steps = new ArrayList<>();
        steps.add(new Step(() -> write(scene.snapshot(null), prefix + "-main.png"), 1200));
        steps.add(new Step(() -> view.selectTab(1), 1200));
        steps.add(new Step(() -> write(scene.snapshot(null), prefix + "-snapshots.png"), 1200));
        steps.add(new Step(() ->
        {
            view.selectTab(0);
            if (view.canDemoFailure())
                view.powerOffSelectedUnchecked();
        }, 1200));
        steps.add(new Step(() -> write(scene.snapshot(null), prefix + "-activity.png"), 1200));
        /* The New VM step finishes asynchronously; give it room. */
        steps.add(new Step(() -> view.prepareNewVmDialog().thenAccept(dialog ->
        {
            dialog.show();
            pause(900, () ->
            {
                write(dialog.getDialogPane().getScene().snapshot(null), prefix + "-newvm.png");
                dialog.close();
            });
        }), 2500));
        /* No javafx.scene.robot here: on a Wayland desktop it asks the user for screen-sharing permission. */
        steps.add(new Step(() ->
        {
            if (scene.lookup(".app-menu-bar") instanceof MenuBar bar && bar.getMenus().size() > 1)
                bar.getMenus().get(1).show();
        }, 800));
        steps.add(new Step(() -> System.out.println("vboxfx: menu open"), 4000));
        steps.add(new Step(() ->
        {
            closeMenus(view);
            toggleTitleBarMenus(view);
        }, 2000));
        steps.add(new Step(() -> System.out.println("vboxfx: switched"), 4000));
        steps.add(new Step(() -> toggleTitleBarMenus(view), 2000));
        steps.add(new Step(Platform::exit, 0));

        pause(firstDelayMs, () -> next(steps, 0));
    }

    private static void closeMenus(ManagerView view)
    {
        if (view.getScene().lookup(".app-menu-bar") instanceof MenuBar bar)
            bar.getMenus().forEach(m -> m.hide());
    }

    /** Flips View > Menus in Title Bar in the current window, as a click would. */
    private static void toggleTitleBarMenus(ManagerView view)
    {
        if (!(view.getScene().lookup(".app-menu-bar") instanceof MenuBar bar))
            return;
        bar.getMenus().stream().flatMap(m -> m.getItems().stream())
           .filter(i -> i instanceof CheckMenuItem && "Menus in Title Bar".equals(i.getText()))
           .map(CheckMenuItem.class::cast)
           .findFirst()
           .ifPresent(c -> c.setSelected(!c.isSelected()));
    }

    private static void next(List<Step> steps, int i)
    {
        if (i >= steps.size())
            return;
        steps.get(i).action().run();
        pause(steps.get(i).pauseMs(), () -> next(steps, i + 1));
    }

    private static void pause(long ms, Runnable then)
    {
        PauseTransition p = new PauseTransition(Duration.millis(ms));
        p.setOnFinished(e -> then.run());
        p.play();
    }

    private static void write(WritableImage image, String path)
    {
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
