package com.tlsim.ui.controller;

import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.ui.SceneManager;
import javafx.collections.FXCollections;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TextField;
import javafx.util.StringConverter;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public class NewGameController implements SceneAwareController {
    @FXML
    private TextField playerNameField;

    @FXML
    private ComboBox<GameConfig.Difficulty> difficultyCombo;

    @FXML
    private Label difficultyInfoLabel;

    @FXML
    private ComboBox<GameConfig.VictoryCondition> victoryConditionCombo;

    @FXML
    private Label victoryInfoLabel;

    @FXML
    private Spinner<Integer> targetYearsSpinner;

    @FXML
    private Spinner<Integer> targetRailShareSpinner;

    @FXML
    private CheckBox randomIncidentsCheckBox;

    @FXML
    private CheckBox politicalShiftsCheckBox;

    @FXML
    private TextField seedField;

    @FXML
    private Button randomizeSeedButton;

    @FXML
    private Label validationErrorLabel;

    @FXML
    private Button backButton;

    @FXML
    private Button startGameButton;

    private SceneManager sceneManager;

    @FXML
    private void initialize() {
        playerNameField.setText("Zarządca");

        difficultyCombo.setItems(FXCollections.observableArrayList(GameConfig.Difficulty.values()));
        difficultyCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(GameConfig.Difficulty difficulty) {
                return difficulty == null ? "" : difficulty.getDisplayName();
            }

            @Override
            public GameConfig.Difficulty fromString(String string) {
                return null;
            }
        });
        difficultyCombo.valueProperty().addListener((obs, oldVal, newVal) -> updateDifficultyDescription(newVal));
        difficultyCombo.setValue(GameConfig.Difficulty.NORMAL);

        victoryConditionCombo.setItems(FXCollections.observableArrayList(GameConfig.VictoryCondition.values()));
        victoryConditionCombo.setConverter(new StringConverter<>() {
            @Override
            public String toString(GameConfig.VictoryCondition condition) {
                return condition == null ? "" : condition.getDisplayName();
            }

            @Override
            public GameConfig.VictoryCondition fromString(String string) {
                return null;
            }
        });
        victoryConditionCombo.valueProperty().addListener((obs, oldVal, newVal) -> updateVictoryDescription(newVal));
        victoryConditionCombo.setValue(GameConfig.VictoryCondition.MODERNIZATION_TERM);

        targetYearsSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(5, 50, 15, 1));
        targetRailShareSpinner.setValueFactory(new SpinnerValueFactory.IntegerSpinnerValueFactory(30, 85, 55, 5));

        randomIncidentsCheckBox.setSelected(true);
        politicalShiftsCheckBox.setSelected(true);
        validationErrorLabel.setText("");
        validationErrorLabel.setVisible(false);
        validationErrorLabel.setManaged(false);
    }

    @Override
    public void setSceneManager(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
    }

    @FXML
    private void handleRandomizeSeed() {
        long generated = ThreadLocalRandom.current().nextLong(1, 999_999L);
        seedField.setText(Long.toString(generated));
        clearValidationError();
    }

    @FXML
    private void handleStartGame() {
        clearValidationError();
        GameConfig config;
        try {
            config = buildConfigFromForm();
        } catch (IllegalArgumentException e) {
            showValidationError(e.getMessage());
            return;
        }

        if (sceneManager != null) {
            GameState state = sceneManager.getGameEngine().startNewGame(config);
            sceneManager.startGameSession(state);
        }
    }

    @FXML
    private void handleBack() {
        if (sceneManager != null) {
            sceneManager.showMainMenu();
        }
    }

    public GameConfig buildConfigFromForm() {
        String playerName = playerNameField.getText() == null ? "" : playerNameField.getText().trim();
        if (playerName.isBlank()) {
            playerName = "Zarządca";
        }

        GameConfig.Difficulty difficulty = difficultyCombo.getValue();
        if (difficulty == null) {
            throw new IllegalArgumentException("Wybierz poziom trudności.");
        }

        GameConfig.VictoryCondition victoryCondition = victoryConditionCombo.getValue();
        if (victoryCondition == null) {
            throw new IllegalArgumentException("Wybierz warunek zakończenia gry.");
        }

        long seed;
        String rawSeed = seedField.getText() == null ? "" : seedField.getText().trim();
        if (rawSeed.isBlank()) {
            seed = ThreadLocalRandom.current().nextLong(1, 999_999L);
        } else {
            try {
                seed = Long.parseLong(rawSeed);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Ziarno mapy (seed) musi być liczbą całkowitą lub pozostać puste.");
            }
        }

        int targetYears = targetYearsSpinner.getValue();
        double targetRailShare = targetRailShareSpinner.getValue() / 100.0;

        return new GameConfig(
                playerName,
                difficulty,
                victoryCondition,
                GameConfig.DEFAULT_START_YEAR,
                targetYears,
                targetRailShare,
                randomIncidentsCheckBox.isSelected(),
                politicalShiftsCheckBox.isSelected(),
                seed
        );
    }

    private void updateDifficultyDescription(GameConfig.Difficulty difficulty) {
        if (difficulty == null || difficultyInfoLabel == null) {
            return;
        }
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pl-PL"));
        difficultyInfoLabel.setText(String.format(
                "Budżet startowy: %s PLN • Dotacje: %.0f%% • Koszty: %.0f%% • Próg bankructwa: %s PLN",
                nf.format(difficulty.getStartingBudget()),
                difficulty.getSubsidyMultiplier() * 100.0,
                difficulty.getCostMultiplier() * 100.0,
                nf.format(difficulty.getBankruptcyThreshold())
        ));
    }

    private void updateVictoryDescription(GameConfig.VictoryCondition condition) {
        if (condition == null || victoryInfoLabel == null) {
            return;
        }
        victoryInfoLabel.setText(condition.getDescription());
        if (targetYearsSpinner != null) {
            targetYearsSpinner.setDisable(condition != GameConfig.VictoryCondition.MODERNIZATION_TERM);
        }
        if (targetRailShareSpinner != null) {
            targetRailShareSpinner.setDisable(condition != GameConfig.VictoryCondition.RAIL_DOMINANCE);
        }
    }

    private void showValidationError(String message) {
        validationErrorLabel.setText(message);
        validationErrorLabel.setVisible(true);
        validationErrorLabel.setManaged(true);
    }

    private void clearValidationError() {
        validationErrorLabel.setText("");
        validationErrorLabel.setVisible(false);
        validationErrorLabel.setManaged(false);
    }
}
