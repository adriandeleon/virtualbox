package org.vboxfx.ui;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;

import org.vboxfx.model.VmItem;

/**
 * Icons for the UI. Actions use Material Design 2 icons (Ikonli), which take
 * the theme's text colour; guest OS icons are the Qt GUI's own images, mapped
 * by os-icons.properties (generated from UIIconPool.cpp).
 */
final class Icons
{
    private static final String OS_DIR = "/org/vboxfx/os/";
    private static final String OS_FALLBACK = "os_other.png";
    private static final Map<String, Image> IMAGES = new HashMap<>();
    private static Properties osMap;

    private Icons() {}

    /** A font icon at the default size set by CSS. */
    static FontIcon of(Ikon ikon)
    {
        return new FontIcon(ikon);
    }

    /**
     * A font icon at a fixed size, for headers and empty states. Set as an
     * inline style: app.css gives every icon a default size, and stylesheet
     * values win over setIconSize(). Appended, because Ikonli keeps the icon
     * font's family in the same inline style.
     */
    static FontIcon of(Ikon ikon, int size)
    {
        FontIcon icon = new FontIcon(ikon);
        String style = icon.getStyle() == null ? "" : icon.getStyle();
        icon.setStyle(style + (style.isEmpty() || style.endsWith(";") ? "" : ";") + "-fx-icon-size: " + size + "px;");
        return icon;
    }

    /** The Qt GUI's icon for a guest OS type id, or the generic one. */
    static ImageView os(String osTypeId, double size)
    {
        ImageView view = new ImageView(osImage(osTypeId));
        view.setFitWidth(size);
        view.setFitHeight(size);
        view.setSmooth(true);
        view.setPreserveRatio(true);
        return view;
    }

    static Image osImage(String osTypeId)
    {
        String file = osMap().getProperty(osTypeId == null ? "" : osTypeId, OS_FALLBACK);
        return IMAGES.computeIfAbsent(file, f ->
        {
            InputStream in = Icons.class.getResourceAsStream(OS_DIR + f);
            if (in == null) /* UIIconPool lists a few images the tree does not have. */
                in = Icons.class.getResourceAsStream(OS_DIR + OS_FALLBACK);
            return new Image(in);
        });
    }

    /** OS icon with a small state dot in its bottom right corner, for machine rows. */
    static Node machine(VmItem vm, double size)
    {
        Region dot = new Region();
        dot.getStyleClass().setAll("state-dot", "badge", vm.stateProperty().get().kind().name().toLowerCase());
        StackPane box = new StackPane(os(vm.osTypeIdProperty().get(), size), dot);
        StackPane.setAlignment(dot, javafx.geometry.Pos.BOTTOM_RIGHT);
        box.setMinSize(size, size);
        box.setMaxSize(size, size);
        return box;
    }

    private static synchronized Properties osMap()
    {
        if (osMap == null)
        {
            osMap = new Properties();
            try (InputStream in = Icons.class.getResourceAsStream(OS_DIR + "os-icons.properties"))
            {
                if (in != null)
                    osMap.load(in);
            }
            catch (IOException e)
            {
                System.err.println("Could not read the OS icon map: " + e);
            }
        }
        return osMap;
    }
}
