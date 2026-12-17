package org.vboxfx.ui;

import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

import atlantafx.base.controls.Spacer;
import atlantafx.base.theme.Styles;

import org.vboxfx.model.Operation;

/**
 * The Activity panel: running and finished operations with progress, and the
 * error text of failed ones. Failures are reported here instead of modal
 * dialogs, like the Qt manager's notification center.
 */
final class OperationsPane extends VBox
{
    private final ObservableList<Operation> operations = FXCollections.observableArrayList(
            op -> new javafx.beans.Observable[] { op.statusProperty(), op.progressProperty(), op.messageProperty() });

    OperationsPane()
    {
        getStyleClass().add("operations-pane");
        setPrefWidth(300);
        setMinWidth(240);

        Label title = new Label("Activity");
        title.getStyleClass().add(Styles.TITLE_4);
        Button clear = new Button("Clear finished");
        clear.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
        clear.setOnAction(e -> operations.removeIf(op -> op.statusProperty().get() != Operation.Status.RUNNING));
        clear.disableProperty().bind(Bindings.createBooleanBinding(
                () -> operations.stream().allMatch(op -> op.statusProperty().get() == Operation.Status.RUNNING),
                operations));
        HBox header = new HBox(8, title, new Spacer(), clear);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(10, 10, 6, 12));

        ListView<Operation> list = new ListView<>(operations);
        list.getStyleClass().add(Styles.DENSE);
        list.setCellFactory(lv -> new OperationCell());
        Label empty = new Label("Nothing yet");
        empty.getStyleClass().add(Styles.TEXT_MUTED);
        list.setPlaceholder(new StackPane(empty));
        VBox.setVgrow(list, Priority.ALWAYS);

        getChildren().setAll(header, list);
    }

    /** Adds a new running operation at the top and returns it. */
    Operation start(String title)
    {
        Operation op = new Operation(title);
        operations.addFirst(op);
        return op;
    }

    long runningCount()
    {
        return operations.stream().filter(op -> op.statusProperty().get() == Operation.Status.RUNNING).count();
    }

    ObservableList<Operation> operations()
    {
        return operations;
    }

    private static final class OperationCell extends ListCell<Operation>
    {
        private final Label title = new Label();
        private final Label detail = new Label();
        private final ProgressBar bar = new ProgressBar();
        private final VBox box = new VBox(4, title, bar, detail);

        OperationCell()
        {
            title.getStyleClass().add(Styles.TEXT_BOLD);
            detail.getStyleClass().add(Styles.TEXT_SMALL);
            /* Wrap long error texts instead of cutting them off: give the labels a width to wrap at. */
            for (Label l : new Label[] { title, detail })
            {
                l.setWrapText(true);
                l.setMaxWidth(250);
                l.setMinHeight(Region.USE_PREF_SIZE);
            }
            bar.setMaxWidth(Double.MAX_VALUE);
            bar.getStyleClass().add(Styles.SMALL);
            box.setPadding(new Insets(4, 2, 4, 2));
            box.setMaxWidth(260);
            setPrefWidth(0);
        }

        @Override
        protected void updateItem(Operation op, boolean empty)
        {
            super.updateItem(op, empty);
            if (empty || op == null)
            {
                setGraphic(null);
                return;
            }
            title.setText(op.titleProperty().get());
            detail.getStyleClass().removeAll(Styles.DANGER, Styles.SUCCESS, Styles.TEXT_MUTED);
            switch (op.statusProperty().get())
            {
                case RUNNING ->
                {
                    double p = op.progressProperty().get();
                    bar.setProgress(p < 0 ? ProgressBar.INDETERMINATE_PROGRESS : p);
                    bar.setVisible(true);
                    bar.setManaged(true);
                    detail.setText(p < 0 ? "Working…" : Math.round(p * 100) + "%");
                    detail.getStyleClass().add(Styles.TEXT_MUTED);
                }
                case SUCCEEDED ->
                {
                    bar.setVisible(false);
                    bar.setManaged(false);
                    detail.setText(String.format("Done in %.1f s", op.elapsedMs() / 1000.0));
                    detail.getStyleClass().add(Styles.SUCCESS);
                }
                case FAILED ->
                {
                    bar.setVisible(false);
                    bar.setManaged(false);
                    detail.setText(op.messageProperty().get());
                    detail.getStyleClass().add(Styles.DANGER);
                }
            }
            setGraphic(box);
        }
    }
}
