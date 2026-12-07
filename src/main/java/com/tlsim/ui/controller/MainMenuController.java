package com.tlsim.ui.controller;

import com.tlsim.persistence.SaveGameException;
import com.tlsim.persistence.SaveSlotInfo;
import com.tlsim.ui.SceneManager;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.Label;

import java.util.List;

public class MainMenuController implements SceneAwareController {
    @FXML
    private Button newGameButton;

    @FXML
    private Button loadGameButton;

    @FXML
    private Button exitButton;

    @FXML
    private Label savesHintLabel;

    private SceneManager sceneManager;

    @Override
    public void setSceneManager(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
        refreshSavesHint();
    }

    @FXML
    private void handleNewGame() {
        if (sceneManager != null) {
            sceneManager.showNewGame();
        }
    }

    @FXML
    private void handleLoadGame() {
        if (sceneManager != null) {
            sceneManager.showLoadGame();
        }
    }

    @FXML
    private void handleExit() {
        if (sceneManager != null) {
            sceneManager.exitApplication();
        }
    }

    private void refreshSavesHint() {
        if (savesHintLabel == null || sceneManager == null) {
            return;
        }
        try {
            List<SaveSlotInfo> saves = sceneManager.getSaveGameService().listSaves();
            if (saves.isEmpty()) {
                savesHintLabel.setText("Brak zapisanych rozgrywek — rozpocznij nową kampanię.");
            } else {
                savesHintLabel.setText("Dostępne zapisy gry: " + saves.size());
            }
        } catch (SaveGameException e) {
            savesHintLabel.setText("Nie udało się sprawdzić katalogu zapisów.");
        }
    }
}
