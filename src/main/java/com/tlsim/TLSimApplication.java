package com.tlsim;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;

public class TLSimApplication extends Application {
    public static final String APP_TITLE = "TLSim - Symulator Logistyki Kolejowej";
    public static final String STARTUP_FXML = "/fxml/StartupView.fxml";
    public static final String STYLESHEET = "/styles/app.css";

    @Override
    public void start(Stage primaryStage) throws IOException {
        URL fxmlUrl = getClass().getResource(STARTUP_FXML);
        if (fxmlUrl == null) {
            throw new IllegalStateException("Brak pliku widoku: " + STARTUP_FXML);
        }

        Parent root = FXMLLoader.load(fxmlUrl);
        Scene scene = new Scene(root, 1200, 760);

        URL cssUrl = getClass().getResource(STYLESHEET);
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        primaryStage.setTitle(APP_TITLE);
        primaryStage.setMinWidth(1024);
        primaryStage.setMinHeight(680);
        primaryStage.setScene(scene);
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
