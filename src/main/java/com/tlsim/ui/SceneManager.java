package com.tlsim.ui;

import com.tlsim.engine.GameEngine;
import com.tlsim.model.GameState;
import com.tlsim.persistence.SaveGameService;
import com.tlsim.ui.controller.SceneAwareController;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

import java.io.IOException;
import java.net.URL;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Objects;

public class SceneManager {
    public static final String MAIN_MENU_FXML = "/fxml/MainMenuView.fxml";
    public static final String NEW_GAME_FXML = "/fxml/NewGameView.fxml";
    public static final String LOAD_GAME_FXML = "/fxml/LoadGameView.fxml";
    public static final String MAIN_GAME_FXML = "/fxml/MainGameView.fxml";
    public static final String STYLESHEET = "/styles/app.css";

    private static final double DEFAULT_WIDTH = 1280.0;
    private static final double DEFAULT_HEIGHT = 800.0;

    private final Stage primaryStage;
    private final GameEngine gameEngine;
    private final SaveGameService saveGameService;
    private GameState currentGameState;

    public SceneManager(Stage primaryStage) {
        this(primaryStage, new GameEngine(), new SaveGameService());
    }

    public SceneManager(Stage primaryStage, GameEngine gameEngine, SaveGameService saveGameService) {
        this.primaryStage = Objects.requireNonNull(primaryStage, "Główne okno Stage jest wymagane.");
        this.gameEngine = Objects.requireNonNull(gameEngine, "Silnik gry jest wymagany.");
        this.saveGameService = Objects.requireNonNull(saveGameService, "Serwis zapisu jest wymagany.");
    }

    public void showMainMenu() {
        switchScene(MAIN_MENU_FXML);
    }

    public void showNewGame() {
        if (getClass().getResource(NEW_GAME_FXML) == null) {
            showInfo("Nowa Gra", "Ekran konfiguracji nowej gry zostanie dodany w kolejnym etapie.");
            return;
        }
        switchScene(NEW_GAME_FXML);
    }

    public void showLoadGame() {
        if (getClass().getResource(LOAD_GAME_FXML) == null) {
            showInfo("Wczytaj Grę", "Ekran wczytywania zapisów zostanie dodany w kolejnym etapie.");
            return;
        }
        switchScene(LOAD_GAME_FXML);
    }

    public void startGameSession(GameState state) {
        this.currentGameState = Objects.requireNonNull(state, "Stan gry jest wymagany.");
        if (getClass().getResource(MAIN_GAME_FXML) != null) {
            switchScene(MAIN_GAME_FXML);
            return;
        }
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pl-PL"));
        showInfo(
                "Rozgrywka gotowa",
                "Uruchomiono sesję dla: " + state.getConfig().getPlayerName()
                        + "\nRok startowy: " + state.getCurrentYear()
                        + "\nBudżet: " + nf.format(state.getBudget()) + " PLN"
                        + "\nMiasta na mapie: " + state.getCities().size()
                        + "\n\nGłówny widok mapy zostanie podłączony w kolejnym kamieniu milowym."
        );
    }

    public void exitApplication() {
        Platform.exit();
    }

    public <T> T switchScene(String fxmlPath) {
        try {
            URL fxmlUrl = getClass().getResource(fxmlPath);
            if (fxmlUrl == null) {
                throw new IllegalStateException("Nie znaleziono pliku widoku: " + fxmlPath);
            }

            FXMLLoader loader = new FXMLLoader(fxmlUrl);
            Parent root = loader.load();
            T controller = loader.getController();
            if (controller instanceof SceneAwareController aware) {
                aware.setSceneManager(this);
            }

            Scene existingScene = primaryStage.getScene();
            if (existingScene == null) {
                Scene scene = new Scene(root, DEFAULT_WIDTH, DEFAULT_HEIGHT);
                applyStylesheet(scene);
                primaryStage.setScene(scene);
            } else {
                existingScene.setRoot(root);
                applyStylesheet(existingScene);
            }
            return controller;
        } catch (IOException e) {
            showError("Błąd ładowania widoku", "Nie udało się załadować ekranu: " + fxmlPath + "\n" + e.getMessage());
            throw new IllegalStateException("Nie udało się załadować widoku: " + fxmlPath, e);
        }
    }

    public void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.initOwner(primaryStage);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        applyAlertStyle(alert);
        alert.showAndWait();
    }

    public void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.initOwner(primaryStage);
        alert.setTitle(title);
        alert.setHeaderText(null);
        alert.setContentText(message);
        applyAlertStyle(alert);
        alert.showAndWait();
    }

    public Stage getPrimaryStage() {
        return primaryStage;
    }

    public GameEngine getGameEngine() {
        return gameEngine;
    }

    public SaveGameService getSaveGameService() {
        return saveGameService;
    }

    public GameState getCurrentGameState() {
        return currentGameState;
    }

    public void setCurrentGameState(GameState currentGameState) {
        this.currentGameState = currentGameState;
    }

    private void applyStylesheet(Scene scene) {
        URL cssUrl = getClass().getResource(STYLESHEET);
        if (cssUrl != null) {
            String external = cssUrl.toExternalForm();
            if (!scene.getStylesheets().contains(external)) {
                scene.getStylesheets().add(external);
            }
        }
    }

    private void applyAlertStyle(Alert alert) {
        URL cssUrl = getClass().getResource(STYLESHEET);
        if (cssUrl != null) {
            alert.getDialogPane().getStylesheets().add(cssUrl.toExternalForm());
            alert.getDialogPane().getStyleClass().add("tls-dialog");
        }
    }
}
