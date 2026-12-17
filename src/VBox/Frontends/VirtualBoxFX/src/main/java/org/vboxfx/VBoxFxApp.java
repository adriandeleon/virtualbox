package org.vboxfx;

import java.util.Objects;
import java.util.prefs.Preferences;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;

import org.vboxfx.ui.DevCapture;
import org.vboxfx.ui.ManagerView;

/**
 * VirtualBoxFX application.
 *
 * System properties:
 *   vbox.home         VirtualBox install / kmk bin directory (required by the XPCOM bridge)
 *   vboxfx.theme      "light" or "dark"; default: the last choice of the Dark toggle
 *   vboxfx.snapshot   if set, write PNGs of the main screens to <value>-*.png, then exit (see DevCapture)
 *   vboxfx.snapshotDelayMs  how long after loading to take the first one (default 1500)
 *   vboxfx.trace      if true, print every Main event with a timestamp
 */
public class VBoxFxApp extends Application
{
    private ManagerView view;

    @Override
    public void start(Stage stage)
    {
        /* -Dvboxfx.theme wins; otherwise the theme last chosen with the Dark toggle. */
        String theme = System.getProperty("vboxfx.theme", "");
        boolean dark = theme.isBlank() ? Preferences.userNodeForPackage(VBoxFxApp.class).getBoolean("dark", false)
                                       : "dark".equalsIgnoreCase(theme);
        view = new ManagerView(dark);

        Scene scene = new Scene(view, 1120, 700);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("app.css")).toExternalForm());
        stage.setTitle("VirtualBoxFX");
        stage.setScene(scene);
        stage.show();

        String snapshot = System.getProperty("vboxfx.snapshot", "");
        view.connect(System.getProperty("vbox.home")).whenComplete((v, t) -> Platform.runLater(() ->
        {
            if (!snapshot.isBlank())
                DevCapture.run(view, snapshot, Long.getLong("vboxfx.snapshotDelayMs", 1500));
        }));
    }

    @Override
    public void stop()
    {
        if (view != null)
            view.shutdown();
    }
}
