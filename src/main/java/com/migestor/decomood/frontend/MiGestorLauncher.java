package com.migestor.decomood.frontend;

import javafx.application.Application;

/** Punto de entrada de la aplicación de escritorio. No iniciar Spring dos veces. */
public final class MiGestorLauncher {
    private MiGestorLauncher() {}

    public static void main(String[] args) {
        Application.launch(JavaFxApplication.class, args);
    }
}
