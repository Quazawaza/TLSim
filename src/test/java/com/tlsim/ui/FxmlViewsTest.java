package com.tlsim.ui;

import com.tlsim.model.GameConfig;
import com.tlsim.ui.controller.LoadGameController;
import com.tlsim.ui.controller.MainMenuController;
import com.tlsim.ui.controller.NewGameController;
import javafx.application.Platform;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.URL;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FxmlViewsTest {
    private static boolean fxInitialized = false;

    @BeforeAll
    static void initJavaFxToolkit() throws Exception {
        if (fxInitialized) {
            return;
        }
        CountDownLatch latch = new CountDownLatch(1);
        try {
            Platform.startup(latch::countDown);
            assertTrue(latch.await(10, TimeUnit.SECONDS));
        } catch (IllegalStateException ignored) {
        }
        fxInitialized = true;
    }

    @Test
    void shouldLoadMainMenuFxmlAndBindController() throws Exception {
        LoadedFxml loaded = loadOnFxThread(SceneManager.MAIN_MENU_FXML);
        assertNotNull(loaded.root());
        assertInstanceOf(MainMenuController.class, loaded.controller());
    }

    @Test
    void shouldLoadNewGameFxmlAndBuildDefaultConfig() throws Exception {
        LoadedFxml loaded = loadOnFxThread(SceneManager.NEW_GAME_FXML);
        assertNotNull(loaded.root());
        NewGameController controller = assertInstanceOf(NewGameController.class, loaded.controller());

        GameConfig config = runOnFxThread(controller::buildConfigFromForm);
        assertEquals(GameConfig.Difficulty.NORMAL, config.getDifficulty());
        assertEquals(GameConfig.VictoryCondition.MODERNIZATION_TERM, config.getVictoryCondition());
        assertEquals(15, config.getTargetYears());
        assertTrue(config.isRandomIncidentsEnabled());
        assertTrue(config.isPoliticalShiftsEnabled());
    }

    @Test
    void shouldLoadLoadGameFxmlAndBindController() throws Exception {
        LoadedFxml loaded = loadOnFxThread(SceneManager.LOAD_GAME_FXML);
        assertNotNull(loaded.root());
        assertInstanceOf(LoadGameController.class, loaded.controller());
    }

    private record LoadedFxml(Parent root, Object controller) {
    }

    private LoadedFxml loadOnFxThread(String resourcePath) throws Exception {
        URL url = getClass().getResource(resourcePath);
        assertNotNull(url, "Brak zasobu FXML: " + resourcePath);
        return runOnFxThread(() -> {
            FXMLLoader loader = new FXMLLoader(url);
            Parent root = loader.load();
            return new LoadedFxml(root, loader.getController());
        });
    }

    private <T> T runOnFxThread(ThrowingSupplier<T> supplier) throws Exception {
        if (Platform.isFxApplicationThread()) {
            return supplier.get();
        }
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Throwable> failure = new AtomicReference<>();

        Platform.runLater(() -> {
            try {
                result.set(supplier.get());
            } catch (Throwable t) {
                failure.set(t);
            } finally {
                latch.countDown();
            }
        });

        assertTrue(latch.await(10, TimeUnit.SECONDS), "Przekroczono czas oczekiwania na wątek JavaFX.");
        if (failure.get() != null) {
            if (failure.get() instanceof Exception ex) {
                throw ex;
            }
            throw new RuntimeException(failure.get());
        }
        return result.get();
    }

    @FunctionalInterface
    private interface ThrowingSupplier<T> {
        T get() throws Exception;
    }
}
