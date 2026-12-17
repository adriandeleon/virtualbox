package org.vboxfx.model;

import javafx.beans.property.DoubleProperty;
import javafx.beans.property.ObjectProperty;
import javafx.beans.property.ReadOnlyStringProperty;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.beans.property.SimpleDoubleProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

/** One long-running action shown in the Activity panel. Only touched on the JavaFX thread. */
public final class Operation
{
    public enum Status { RUNNING, SUCCEEDED, FAILED }

    private final ReadOnlyStringWrapper title = new ReadOnlyStringWrapper();
    private final DoubleProperty progress = new SimpleDoubleProperty(-1);
    private final ObjectProperty<Status> status = new SimpleObjectProperty<>(Status.RUNNING);
    private final StringProperty message = new SimpleStringProperty("");
    private final long startedMs = System.currentTimeMillis();
    private long finishedMs;

    public Operation(String title)
    {
        this.title.set(title);
    }

    public void succeed()
    {
        finishedMs = System.currentTimeMillis();
        progress.set(1);
        status.set(Status.SUCCEEDED);
    }

    public void fail(String why)
    {
        finishedMs = System.currentTimeMillis();
        message.set(why);
        status.set(Status.FAILED);
    }

    public ReadOnlyStringProperty titleProperty() { return title.getReadOnlyProperty(); }
    /** 0..1, or negative while the amount of work is unknown. */
    public DoubleProperty progressProperty() { return progress; }
    public ObjectProperty<Status> statusProperty() { return status; }
    public StringProperty messageProperty() { return message; }

    public long elapsedMs()
    {
        return (finishedMs != 0 ? finishedMs : System.currentTimeMillis()) - startedMs;
    }
}
