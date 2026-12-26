package org.vboxfx;

import java.util.List;
import java.util.Objects;
import java.util.prefs.Preferences;

import javafx.application.Application;
import javafx.application.ColorScheme;
import javafx.application.Platform;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.ListChangeListener;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.control.Label;
import javafx.scene.control.MenuBar;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HeaderBar;
import javafx.scene.layout.HeaderDragType;
import javafx.stage.Stage;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import javafx.util.Subscription;

import org.vboxfx.ui.DevCapture;
import org.vboxfx.ui.ManagerView;

/**
 * VirtualBoxFX application.
 *
 * The arguments are files to open once connected (see ManagerView.openFiles).
 *
 * System properties:
 *   vbox.home              VirtualBox install / kmk bin directory (required by the XPCOM bridge)
 *   vboxfx.theme           "light" or "dark"; default: the last choice of the Dark toggle
 *   vboxfx.titleBarMenus   "true" or "false"; default: the last choice of View > Menus in Title Bar
 *   vboxfx.snapshot        if set, write PNGs of the main screens to <value>-*.png, then exit (see DevCapture)
 *   vboxfx.snapshotDelayMs how long after loading to take the first one (default 1500)
 *   vboxfx.trace           if true, print every Main event with a timestamp
 */
public class VBoxFxApp extends Application
{
    private static final String PREF_TITLE_BAR_MENUS = "titleBarMenus";
    private static final String TITLE = "VirtualBoxFX";

    private final Preferences prefs = Preferences.userNodeForPackage(VBoxFxApp.class);
    /** Menus drawn in the window's title bar (StageStyle.EXTENDED) instead of under it. */
    private final BooleanProperty titleBarMenus = new SimpleBooleanProperty();
    private ManagerView view;
    private Stage stage;
    private Subscription stageSubscriptions = Subscription.EMPTY;

    @Override
    public void start(Stage primary)
    {
        /* VirtualBox's icon (src/VBox/Artwork/OSE) on every window and dialog of the app. */
        List<Image> icons = List.of(16, 32, 48, 64, 128).stream()
                .map(px -> new Image(Objects.requireNonNull(
                        getClass().getResource("app/virtualbox-" + px + "px.png")).toExternalForm()))
                .toList();
        Window.getWindows().addListener((ListChangeListener<Window>) c ->
        {
            while (c.next())
                for (Window w : c.getAddedSubList())
                    if (w instanceof Stage s && s.getIcons().isEmpty())
                        s.getIcons().setAll(icons);
        });

        /* -Dvboxfx.theme wins; otherwise the theme last chosen with the Dark toggle. */
        String theme = System.getProperty("vboxfx.theme", "");
        boolean dark = theme.isBlank() ? prefs.getBoolean("dark", false) : "dark".equalsIgnoreCase(theme);
        view = new ManagerView(dark);

        String menus = System.getProperty("vboxfx.titleBarMenus", "");
        titleBarMenus.set(menus.isBlank() ? prefs.getBoolean(PREF_TITLE_BAR_MENUS, true) : Boolean.parseBoolean(menus));
        showWindow(primary, null);

        /* A stage's style is fixed once shown, so switching opens a new window in the same place. */
        titleBarMenus.addListener((o, was, on) ->
        {
            prefs.putBoolean(PREF_TITLE_BAR_MENUS, on);
            Platform.runLater(() -> showWindow(new Stage(), stage));
        });

        String snapshot = System.getProperty("vboxfx.snapshot", "");
        view.connect(System.getProperty("vbox.home")).whenComplete((v, t) -> Platform.runLater(() ->
        {
            if (!snapshot.isBlank())
                DevCapture.run(view, snapshot, Long.getLong("vboxfx.snapshotDelayMs", 1500));
            else if (t == null)
                view.openFiles(getParameters().getRaw());
        }));
    }

    /**
     * Shows the manager in next, with the menus in its title bar or under it,
     * then closes previous (if any) after taking over its size and position.
     */
    private void showWindow(Stage next, Stage previous)
    {
        boolean inTitleBar = titleBarMenus.get();
        next.initStyle(inTitleBar ? StageStyle.EXTENDED : StageStyle.DECORATED);

        if (previous != null)
            ((BorderPane) previous.getScene().getRoot()).setCenter(null); /* Release the view. */
        MenuBar menuBar = view.createMenuBar(titleBarMenus, Platform::exit);
        BorderPane root = new BorderPane(view);
        root.setTop(inTitleBar ? titleBar(menuBar) : menuBar);

        Scene scene = new Scene(root, 1180, 720);
        scene.getStylesheets().add(Objects.requireNonNull(getClass().getResource("app.css")).toExternalForm());
        view.openFilesDroppedOn(scene);
        next.setTitle(TITLE);
        next.setScene(scene);
        if (previous != null)
        {
            next.setX(previous.getX());
            next.setY(previous.getY());
            next.setWidth(previous.getWidth());
            next.setHeight(previous.getHeight());
            next.setMaximized(previous.isMaximized());
        }

        /* The window's own minimise/maximise/close buttons follow the app theme, not the desktop's. */
        stageSubscriptions.unsubscribe();
        stageSubscriptions = view.darkProperty().subscribe(dark ->
                HeaderBar.setSystemColorScheme(next, dark ? ColorScheme.DARK : ColorScheme.LIGHT));

        next.show();
        stage = next;
        if (previous != null)
            previous.hide();
    }

    /** Menus on the left, the title in the middle, the system buttons on the right. */
    private static HeaderBar titleBar(MenuBar menuBar)
    {
        Label title = new Label(TITLE);
        title.getStyleClass().add("title-bar-title");
        /* Let clicks on the title fall through to the bar, so it drags the window too. */
        HeaderBar.setDragType(title, HeaderDragType.TRANSPARENT);
        HeaderBar bar = new HeaderBar(menuBar, title, null);
        bar.getStyleClass().add("title-bar");
        return bar;
    }

    @Override
    public void stop()
    {
        if (view != null)
            view.shutdown();
    }
}
