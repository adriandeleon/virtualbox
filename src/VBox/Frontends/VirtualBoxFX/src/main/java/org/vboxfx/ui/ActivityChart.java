package org.vboxfx.ui;

import java.util.ArrayList;
import java.util.List;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Line;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.PathElement;
import javafx.scene.shape.Rectangle;

import atlantafx.base.theme.Styles;

import org.vboxfx.model.ActivityHistory;
import org.vboxfx.model.ActivityHistory.Point;
import org.vboxfx.model.ActivityMetric;

/**
 * A line chart of one metric over the last two minutes, the latest reading at
 * the right edge. Under the pointer it names the values at that moment. The
 * colours are in app.css, so that they follow the theme.
 */
final class ActivityChart extends Region
{
    private static final double LEFT = 74, RIGHT = 10, TOP = 8, BOTTOM = 20;

    private final ActivityMetric metric;
    private final List<Line> grid = List.of(new Line(), new Line(), new Line());
    private final List<Label> scale = List.of(new Label(), new Label(), new Label());
    private final List<Label> times = List.of(new Label("2 min ago"), new Label("1 min ago"), new Label("Now"));
    private final List<Path> areas = new ArrayList<>();
    private final List<Path> lines = new ArrayList<>();
    private final Line cursor = new Line();
    private final VBox tip = new VBox(2);
    private final Label none = new Label();
    private final Rectangle clip = new Rectangle();

    private List<Point> points = List.of();
    private double maximum = 1;
    /** Where the pointer is, or negative. */
    private double pointerX = -1;

    ActivityChart(ActivityMetric metric)
    {
        this.metric = metric;
        getStyleClass().add("activity-chart");
        setMinSize(220, 112);
        setPrefHeight(124);
        grid.forEach(l -> l.getStyleClass().add("activity-grid"));
        for (Label l : scale)
            l.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        for (Label l : times)
            l.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        for (int i = 0; i < metric.series().size(); i++)
        {
            areas.add(path("activity-area", i));
            lines.add(path("activity-line", i));
        }
        cursor.getStyleClass().add("activity-cursor");
        tip.getStyleClass().add("activity-tip");
        tip.setMouseTransparent(true);
        tip.setManaged(false);
        none.getStyleClass().add(Styles.TEXT_MUTED);
        none.setAlignment(Pos.CENTER);
        none.setWrapText(true);
        setClip(clip);
        getChildren().addAll(grid);
        getChildren().addAll(scale);
        getChildren().addAll(times);
        getChildren().addAll(areas);
        getChildren().addAll(lines);
        getChildren().addAll(cursor, none, tip);
        setOnMouseMoved(e -> point(e.getX()));
        setOnMouseExited(e -> point(-1));
        point(-1);
    }

    private static Path path(String style, int series)
    {
        Path p = new Path();
        p.getStyleClass().setAll(style, "series-" + series);
        p.setManaged(false);
        return p;
    }

    /**
     * @param max what the scale ends at
     * @param why shown in place of the lines when there are no points
     */
    void show(List<Point> points, double max, String why)
    {
        this.points = points;
        maximum = max;
        none.setText(points.isEmpty() ? why : "");
        boolean axes = none.getText().isEmpty();
        grid.forEach(l -> l.setVisible(axes));
        scale.forEach(l -> l.setVisible(axes));
        times.forEach(l -> l.setVisible(axes));
        scale.get(0).setText(metric.format(max));
        scale.get(1).setText(metric.format(max / 2));
        scale.get(2).setText(metric.format(0));
        requestLayout();
    }

    private void point(double x)
    {
        pointerX = x;
        requestLayout();
    }

    private double x(Point p)
    {
        return LEFT + (getWidth() - LEFT - RIGHT) * (1 - p.ago() / ActivityHistory.SECONDS);
    }

    private double y(double value)
    {
        return TOP + (getHeight() - TOP - BOTTOM) * (1 - Math.min(value, maximum) / maximum);
    }

    @Override
    protected void layoutChildren()
    {
        double w = getWidth(), h = getHeight(), bottom = h - BOTTOM;
        clip.setWidth(w);
        clip.setHeight(h);
        for (int i = 0; i < 3; i++)
        {
            double y = Math.round(TOP + (bottom - TOP) * i / 2) + 0.5;
            place(grid.get(i), LEFT, y, w - RIGHT, y);
            Label s = scale.get(i), t = times.get(i);
            s.autosize();
            s.relocate(LEFT - 8 - s.getWidth(), y - s.getHeight() / 2);
            t.autosize();
            double middle = LEFT + (w - LEFT - RIGHT) * i / 2;
            t.relocate(i == 0 ? middle : i == 1 ? middle - t.getWidth() / 2 : middle - t.getWidth(), bottom + 3);
        }
        none.resizeRelocate(LEFT, TOP, w - LEFT - RIGHT, bottom - TOP);
        for (int i = 0; i < lines.size(); i++)
            draw(i, bottom);
        drawPointer(bottom);
    }

    private void draw(int series, double bottom)
    {
        List<PathElement> line = new ArrayList<>(), area = new ArrayList<>();
        double last = 0;
        for (Point p : points)
        {
            double x = x(p), y = y(p.values()[series]);
            if (p.after())
            {
                line.add(new LineTo(x, y));
                area.add(new LineTo(x, y));
            }
            else
            {
                if (!area.isEmpty())
                    area.add(new LineTo(last, bottom));
                line.add(new MoveTo(x, y));
                line.add(new LineTo(x, y)); /* A single reading is a dot. */
                area.add(new MoveTo(x, bottom));
                area.add(new LineTo(x, y));
            }
            last = x;
        }
        if (!area.isEmpty())
            area.add(new LineTo(last, bottom));
        lines.get(series).getElements().setAll(line);
        areas.get(series).getElements().setAll(area);
    }

    /** The line through the reading nearest to the pointer, and its values. */
    private void drawPointer(double bottom)
    {
        Point near = null;
        if (pointerX >= LEFT && pointerX <= getWidth() - RIGHT)
            for (Point p : points)
                if (near == null || Math.abs(x(p) - pointerX) < Math.abs(x(near) - pointerX))
                    near = p;
        /* Not in the middle of a gap. */
        if (near != null && Math.abs(x(near) - pointerX) > 24)
            near = null;
        cursor.setVisible(near != null);
        tip.setVisible(near != null);
        if (near == null)
            return;
        double x = Math.round(x(near)) + 0.5;
        place(cursor, x, TOP, x, bottom);
        List<Node> rows = new ArrayList<>();
        for (int i = 0; i < metric.series().size(); i++)
        {
            Label value = new Label(metric.format(near.values()[i]));
            value.getStyleClass().add(Styles.TEXT_BOLD);
            HBox row = new HBox(6, key(i), value, muted(metric.series().get(i).name()));
            row.setAlignment(Pos.CENTER_LEFT);
            rows.add(row);
        }
        long ago = Math.round(near.ago());
        rows.add(muted(ago == 0 ? "Now" : ago + " s ago"));
        tip.getChildren().setAll(rows);
        tip.applyCss();
        tip.autosize();
        double left = x + 10 + tip.getWidth() > getWidth() ? x - 10 - tip.getWidth() : x + 10;
        tip.relocate(Math.max(0, left), TOP);
        tip.layout();
    }

    private static Label muted(String text)
    {
        Label l = new Label(text);
        l.getStyleClass().addAll(Styles.TEXT_SMALL, Styles.TEXT_MUTED);
        return l;
    }

    private static void place(Line l, double x1, double y1, double x2, double y2)
    {
        l.setStartX(x1);
        l.setStartY(y1);
        l.setEndX(x2);
        l.setEndY(y2);
    }

    /** A short stroke in a series' colour, to put beside its name. */
    static Region key(int series)
    {
        Region r = new Region();
        r.getStyleClass().setAll("activity-key", "series-" + series);
        return r;
    }
}
