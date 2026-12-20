package com.migestor.decomood.frontend;

import com.migestor.decomood.DecomoodApplication;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.Objects;

/** Un único contexto Spring para toda la vida de JavaFX. */
public class JavaFxApplication extends Application {

    private ConfigurableApplicationContext contexto;
    private MainView vista;
    private Throwable errorInicio;

    @Override
    public void init() {
        try {
            contexto = new SpringApplicationBuilder(DecomoodApplication.class)
                    .web(WebApplicationType.NONE)
                    .headless(false)
                    .run(getParameters().getRaw().toArray(String[]::new));
        } catch (Exception ex) {
            errorInicio = ex;
        }
    }

    @Override
    public void start(Stage stage) {
        if (errorInicio != null) {
            Alert alerta = new Alert(Alert.AlertType.ERROR);
            alerta.setTitle("MiGestor");
            alerta.setHeaderText("No se pudo iniciar el backend");
            alerta.setContentText(Formatos.mensajeError(errorInicio));
            alerta.showAndWait();
            javafx.application.Platform.exit();
            return;
        }

        try {
            BackendGateway backend = new BackendGateway(contexto);
            vista = new MainView(stage, backend, getHostServices());
            Scene scene = new Scene(vista.root(), 1280, 800);
            scene.getStylesheets().add(Objects.requireNonNull(
                    getClass().getResource("/frontend/dark.css")).toExternalForm());

            stage.setTitle("MiGestor · Decomood");
            stage.setMinWidth(1000);
            stage.setMinHeight(680);
            stage.setScene(scene);
            stage.show();
            vista.mostrarInicio();
        } catch (Exception ex) {
            Alert alerta = new Alert(Alert.AlertType.ERROR);
            alerta.setTitle("MiGestor");
            alerta.setHeaderText("No se pudo cargar la interfaz");
            alerta.setContentText(Formatos.mensajeError(ex));
            alerta.showAndWait();
            javafx.application.Platform.exit();
        }
    }

    @Override
    public void stop() {
        if (vista != null) vista.close();
        if (contexto != null) contexto.close();
    }
}
