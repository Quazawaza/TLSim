package com.tlsim;

import com.tlsim.ui.SceneManager;
import javafx.application.Application;
import javafx.stage.Stage;

public class TLSimApplication extends Application {
    public static final String APP_TITLE = "TLSim - Symulator Logistyki Kolejowej";
    public static final String MAIN_MENU_FXML = SceneManager.MAIN_MENU_FXML;
    public static final String STYLESHEET = SceneManager.STYLESHEET;

    @Override
    public void start(Stage primaryStage) {
        primaryStage.setTitle(APP_TITLE);
        primaryStage.setMinWidth(1024);
        primaryStage.setMinHeight(680);

        SceneManager sceneManager = new SceneManager(primaryStage);
        sceneManager.showMainMenu();
        primaryStage.show();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
