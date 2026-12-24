package org.vboxfx;

import javafx.application.Application;

/**
 * Plain main class so the app can start with JavaFX on the class path
 * (the JavaFX launcher refuses a main class that extends Application there).
 */
public final class Launcher
{
    private Launcher() {}

    public static void main(String[] args)
    {
        Application.launch(VBoxFxApp.class, args);
    }
}
