package org.vboxfx.ui;

import java.io.ByteArrayInputStream;
import java.util.function.Supplier;

import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.image.PixelFormat;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javafx.util.Duration;

import org.vboxfx.api.ScreenImage;
import org.vboxfx.api.VBoxClient;
import org.vboxfx.model.VmItem;

/**
 * A small live picture of the selected machine's first screen, as in the Qt
 * manager. A running machine is asked again at every interval, but only while
 * the preview can be seen and the last answer has arrived; a paused or saved
 * machine's screen does not change, so it is read once and shown dimmed.
 */
final class ScreenPreview extends StackPane
{
    static final int WIDTH = 256;
    private static final int HEIGHT = 160;

    private final int width, height;
    private final Supplier<VBoxClient> client;
    private final ImageView view = new ImageView();
    private final Label text = new Label();
    private final Timeline timer = new Timeline();
    private VmItem vm;
    private int intervalMs = 1000;
    private boolean active = true;
    private boolean asking;
    /** A paused or saved machine's screen has been read. */
    private boolean done;
    /** Changes with the machine and its state, so that a late answer is dropped. */
    private int generation;

    ScreenPreview(Supplier<VBoxClient> client)
    {
        this(client, WIDTH, HEIGHT);
    }

    ScreenPreview(Supplier<VBoxClient> client, int width, int height)
    {
        this.client = client;
        this.width = width;
        this.height = height;
        getStyleClass().add("screen-preview");
        setMinSize(width, height);
        setPrefSize(width, height);
        setMaxSize(width, height);
        view.setPreserveRatio(true);
        view.setFitWidth(width);
        view.setFitHeight(height);
        text.setWrapText(true);
        text.setMaxWidth(width - 32);
        text.setAlignment(Pos.CENTER);
        text.setMinHeight(Region.USE_PREF_SIZE);
        getChildren().setAll(view, text);
        timer.setCycleCount(Animation.INDEFINITE);
        setInterval(intervalMs);
    }

    /** Shows item's screen, or nothing for null. Also to be called when its state changes. */
    void show(VmItem item)
    {
        boolean same = vm != null && item != null && vm.id().equals(item.id());
        vm = item;
        generation++;
        done = false;
        boolean live = live();
        /* While a machine is being saved, say, its last picture stays. */
        if (!same || !(live || vm.stateProperty().get().isBusy()))
            clear(item == null ? "" : live ? "" : "The preview appears when the machine runs");
        restart();
    }

    /** Milliseconds between pictures; 0 turns the preview off. */
    void setInterval(int ms)
    {
        intervalMs = ms;
        timer.stop();
        timer.getKeyFrames().clear();
        if (ms > 0)
            timer.getKeyFrames().setAll(new KeyFrame(Duration.millis(ms), e -> tick()));
        done = false;
        restart();
    }

    /** Whether the preview can be seen: its tab is selected and its section is open. */
    void setActive(boolean on)
    {
        if (active == on)
            return;
        active = on;
        restart();
    }

    private boolean live()
    {
        return vm != null && vm.accessibleProperty().get()
               && (vm.stateProperty().get().canShow() || vm.stateProperty().get().hasSavedState());
    }

    private void restart()
    {
        timer.stop();
        if (intervalMs == 0)
        {
            if (live())
                clear("The preview is off");
            return;
        }
        if (!active || !live() || done)
            return;
        timer.play();
        tick();
    }

    private void tick()
    {
        if (asking || client.get() == null || !live() || !seen())
            return;
        double scale = getScene().getWindow().getRenderScaleX();
        int gen = generation;
        boolean still = !vm.stateProperty().get().canShow() || vm.stateProperty().get().isPaused();
        asking = true;
        if (Boolean.getBoolean("vboxfx.trace"))
            System.out.printf("[%d] preview of %s%n", System.currentTimeMillis(), vm.nameProperty().get());
        client.get().screen(vm.id(), (int) Math.round(width * scale), (int) Math.round(height * scale))
              .whenCompleteAsync((image, t) ->
              {
                  asking = false;
                  if (gen != generation)
                  {
                      tick(); /* For the machine shown now, without waiting for the next interval. */
                      return;
                  }
                  if (intervalMs == 0)
                      return;
                  if (image == null)
                      clear("No picture of the screen");
                  else
                      draw(image, still);
                  /* A failure may pass, as while the machine is starting up. */
                  if (still && t == null)
                  {
                      done = true;
                      timer.stop();
                  }
              }, Platform::runLater);
    }

    private boolean seen()
    {
        return active && getScene() != null && getScene().getWindow() instanceof Stage s && s.isShowing()
               && !s.isIconified();
    }

    private void draw(ScreenImage image, boolean dim)
    {
        if (image.png() != null)
            view.setImage(new Image(new ByteArrayInputStream(image.png())));
        else
        {
            WritableImage pixels = new WritableImage(image.width(), image.height());
            pixels.getPixelWriter().setPixels(0, 0, image.width(), image.height(), PixelFormat.getByteBgraInstance(),
                                              image.bgra(), 0, image.width() * 4);
            view.setImage(pixels);
        }
        view.setOpacity(dim ? 0.5 : 1);
        text.setText("");
    }

    private void clear(String why)
    {
        view.setImage(null);
        text.setText(why);
    }

    /** For DevCapture: the size of the picture shown, or why there is none. */
    String stateForCapture()
    {
        return view.getImage() == null ? text.getText()
               : (int) view.getImage().getWidth() + "x" + (int) view.getImage().getHeight()
                 + (view.getOpacity() < 1 ? " dimmed" : "") + (timer.getStatus() == Animation.Status.RUNNING ? ", live" : "");
    }
}
