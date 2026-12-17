/**
 * VirtualBoxFX manager. vboxjxpcom is the generated Main API bridge; it is not
 * modular, so it is used as an automatic module named after its jar.
 */
@SuppressWarnings("requires-automatic") /* vboxjxpcom.jar has no module descriptor. */
module org.vboxfx
{
    requires javafx.controls;
    requires atlantafx.base;
    requires org.kordamp.ikonli.javafx;
    requires org.kordamp.ikonli.material2;
    requires java.desktop;   /* ImageIO for window snapshots. */
    requires java.prefs;     /* App-only preferences (theme). */
    requires vboxjxpcom;

    exports org.vboxfx to javafx.graphics;
    opens org.vboxfx to javafx.graphics;
}
