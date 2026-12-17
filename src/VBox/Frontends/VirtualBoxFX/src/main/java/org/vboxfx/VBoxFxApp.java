package org.vboxfx;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Objects;

import javax.imageio.ImageIO;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javafx.util.Duration;

import org.vboxfx.ui.ManagerView;

/**
 * VirtualBoxFX application.
 *
 * System properties:
 *   vbox.home         VirtualBox install / kmk bin directory (required by the XPCOM bridge)
 *   vboxfx.theme      "light" (default) or "dark"
 *   vboxfx.snapshot   if set, write a PNG of the window to this path once loaded, then exit
 *   vboxfx.snapshotDelayMs  how long after loading to take that snapshot (default 1500)
 *   vboxfx.trace      if true, print every Main event with a timestamp
 */
public class VBoxFxApp extends Application
{
    private ManagerView view;

    @Override
    public void start(Stage stage)
    {
        boolean dark = "dark".equalsIgnoreCase(System.getProperty("vboxfx.theme"));
        view = new ManagerView(dark);

        Scene scene = new Scene(view, 1040, 660);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("app.css")).toExternalForm());
        stage.setTitle("VirtualBoxFX — Manager (spike)");
        stage.setScene(scene);
        stage.show();

        String snapshot = System.getProperty("vboxfx.snapshot", "");
        view.connect(System.getProperty("vbox.home")).whenComplete((v, t) -> Platform.runLater(() ->
        {
            if (!snapshot.isBlank())
            {
                /* Give layout and the first events a moment before capturing. */
                long delayMs = Long.getLong("vboxfx.snapshotDelayMs", 1500);
                PauseTransition pause = new PauseTransition(Duration.millis(delayMs));
                pause.setOnFinished(e ->
                {
                    writePng(scene.snapshot(null), new File(snapshot));
                    Platform.exit();
                });
                pause.play();
            }
        }));
    }

    @Override
    public void stop()
    {
        if (view != null)
            view.shutdown();
    }

    private static void writePng(WritableImage image, File file)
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
            ImageIO.write(out, "png", file);
            System.out.println("snapshot written to " + file);
        }
        catch (Exception e)
        {
            System.err.println("snapshot failed: " + e);
        }
    }
}
