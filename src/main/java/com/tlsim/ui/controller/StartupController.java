package com.tlsim.ui.controller;

import javafx.fxml.FXML;
import javafx.scene.control.Label;

public class StartupController {
    @FXML
    private Label subtitleLabel;

    @FXML
    private void initialize() {
        if (subtitleLabel != null) {
            subtitleLabel.setText("Szkielet aplikacji JavaFX 21 gotowy do dalszej rozbudowy.");
        }
    }
}
