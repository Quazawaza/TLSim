package com.tlsim.ui.controller;

import com.tlsim.model.GameState;
import com.tlsim.persistence.SaveGameException;
import com.tlsim.persistence.SaveSlotInfo;
import com.tlsim.ui.SceneManager;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;

import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

public class LoadGameController implements SceneAwareController {
    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.systemDefault());

    @FXML
    private TableView<SaveSlotInfo> savesTable;

    @FXML
    private TableColumn<SaveSlotInfo, String> nameColumn;

    @FXML
    private TableColumn<SaveSlotInfo, String> yearColumn;

    @FXML
    private TableColumn<SaveSlotInfo, String> budgetColumn;

    @FXML
    private TableColumn<SaveSlotInfo, String> difficultyColumn;

    @FXML
    private TableColumn<SaveSlotInfo, String> modifiedColumn;

    @FXML
    private Label statusLabel;

    @FXML
    private Button backButton;

    @FXML
    private Button refreshButton;

    @FXML
    private Button deleteButton;

    @FXML
    private Button loadButton;

    private final ObservableList<SaveSlotInfo> saveItems = FXCollections.observableArrayList();
    private final NumberFormat currencyFormat = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pl-PL"));

    private SceneManager sceneManager;

    @FXML
    private void initialize() {
        nameColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().displayName()));
        yearColumn.setCellValueFactory(cell -> new SimpleStringProperty(Integer.toString(cell.getValue().year())));
        budgetColumn.setCellValueFactory(cell -> new SimpleStringProperty(currencyFormat.format(cell.getValue().budget()) + " PLN"));
        difficultyColumn.setCellValueFactory(cell -> new SimpleStringProperty(cell.getValue().difficultyName()));
        modifiedColumn.setCellValueFactory(cell -> new SimpleStringProperty(DATE_FORMATTER.format(cell.getValue().lastModified())));

        savesTable.setItems(saveItems);
        savesTable.setPlaceholder(new Label("Brak zapisanych rozgrywek w katalogu saves/."));

        savesTable.getSelectionModel().selectedItemProperty().addListener((obs, oldSel, newSel) -> {
            boolean hasSelection = newSel != null;
            loadButton.setDisable(!hasSelection);
            deleteButton.setDisable(!hasSelection);
            if (hasSelection) {
                statusLabel.setText("Wybrano zapis: " + newSel.displayName() + " (rok " + newSel.year() + ").");
            } else {
                statusLabel.setText("Wybierz zapis z listy, aby wczytać lub usunąć rozgrywkę.");
            }
        });

        savesTable.setRowFactory(tv -> {
            TableRow<SaveSlotInfo> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    handleLoadSelected();
                }
            });
            return row;
        });

        loadButton.setDisable(true);
        deleteButton.setDisable(true);
    }

    @Override
    public void setSceneManager(SceneManager sceneManager) {
        this.sceneManager = sceneManager;
        refreshSaves();
    }

    @FXML
    private void handleRefresh() {
        refreshSaves();
    }

    @FXML
    private void handleLoadSelected() {
        SaveSlotInfo selected = savesTable.getSelectionModel().getSelectedItem();
        if (selected == null || sceneManager == null) {
            return;
        }
        try {
            GameState loadedState = sceneManager.getSaveGameService().loadGame(selected.slotName());
            sceneManager.startGameSession(loadedState);
        } catch (SaveGameException e) {
            sceneManager.showError("Błąd wczytywania zapisu", e.getMessage());
            refreshSaves();
        }
    }

    @FXML
    private void handleDeleteSelected() {
        SaveSlotInfo selected = savesTable.getSelectionModel().getSelectedItem();
        if (selected == null || sceneManager == null) {
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.initOwner(sceneManager.getPrimaryStage());
        confirm.setTitle("Usuwanie zapisu");
        confirm.setHeaderText(null);
        confirm.setContentText("Czy na pewno chcesz trwale usunąć zapis „" + selected.displayName() + "”?");
        Optional<ButtonType> result = confirm.showAndWait();

        if (result.isPresent() && result.get() == ButtonType.OK) {
            try {
                sceneManager.getSaveGameService().deleteSave(selected.slotName());
                refreshSaves();
            } catch (SaveGameException e) {
                sceneManager.showError("Błąd usuwania zapisu", e.getMessage());
            }
        }
    }

    @FXML
    private void handleBack() {
        if (sceneManager != null) {
            sceneManager.showMainMenu();
        }
    }

    private void refreshSaves() {
        if (sceneManager == null) {
            return;
        }
        try {
            List<SaveSlotInfo> saves = sceneManager.getSaveGameService().listSaves();
            saveItems.setAll(saves);
            if (saves.isEmpty()) {
                statusLabel.setText("Nie znaleziono żadnych zapisów gry.");
            } else {
                statusLabel.setText("Znaleziono zapisów: " + saves.size() + ". Wybierz pozycję z listy.");
            }
        } catch (SaveGameException e) {
            saveItems.clear();
            statusLabel.setText("Błąd odczytu katalogu zapisów.");
            sceneManager.showError("Błąd odczytu zapisów", e.getMessage());
        }
    }
}
