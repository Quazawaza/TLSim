package com.tlsim.persistence;

import com.tlsim.engine.GameEngine;
import com.tlsim.engine.ResearchService;
import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.Tender;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SaveGameServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldSaveAndLoadFullMultiYearGameStateAccurately() throws Exception {
        GameEngine engine = new GameEngine();
        GameState state = engine.startNewGame(new GameConfig(
                "Tomasz",
                GameConfig.Difficulty.EASY,
                GameConfig.VictoryCondition.MODERNIZATION_TERM,
                1995, 15, 0.55, true, true, 77L
        ));

        engine.buildTrack(state, "C_POR", "C_POL", TrackSegment.TrackType.SINGLE_TRACK, true);
        engine.buyTrain(state, TrainType.ELECTRIC_REGIONAL, "Bałtyk 1");
        engine.startTechnologyResearch(state, ResearchService.TECH_DIAGNOSTICS);
        Tender firstTender = state.getTenders().stream().filter(Tender::isOpen).findFirst().orElseThrow();
        engine.submitTenderBid(state, firstTender.getId());
        engine.setMaintenanceLevel(state, GameState.MaintenanceLevel.PREVENTIVE);

        engine.advanceYear(state);
        engine.advanceYear(state);

        SaveGameService service = new SaveGameService(tempDir);
        SaveSlotInfo info = service.saveGame("Kampania 1997", state);

        assertEquals("Kampania_1997", info.slotName());
        assertEquals("Kampania 1997", info.displayName());
        assertEquals(state.getCurrentYear(), info.year());
        assertEquals(state.getBudget(), info.budget());
        assertTrue(Files.exists(info.filePath()));

        GameState loaded = service.loadGame(info.slotName());
        assertEquals(state.getCurrentYear(), loaded.getCurrentYear());
        assertEquals(state.getBudget(), loaded.getBudget());
        assertEquals(state.getMinistryTrust(), loaded.getMinistryTrust());
        assertEquals(state.getMaintenanceLevel(), loaded.getMaintenanceLevel());
        assertEquals(state.getCities().size(), loaded.getCities().size());
        assertEquals(state.getTracks().size(), loaded.getTracks().size());
        assertEquals(state.getFleet().size(), loaded.getFleet().size());
        assertEquals(state.getRoutes().size(), loaded.getRoutes().size());
        assertEquals(state.getYearReports().size(), loaded.getYearReports().size());
        assertTrue(loaded.isTechnologyUnlocked(ResearchService.TECH_DIAGNOSTICS));
        assertNotNull(loaded.getActiveMinistryGoal());
    }

    @Test
    void shouldListSavesSortedByLastModifiedDescendingAndDeleteSave() throws Exception {
        GameEngine engine = new GameEngine();
        SaveGameService service = new SaveGameService(tempDir);

        GameState state1 = engine.startNewGame(GameConfig.defaultConfig());
        GameState state2 = engine.startNewGame(GameConfig.defaultConfig());
        engine.advanceYear(state2);

        SaveSlotInfo older = service.saveGame("Zapis A", state1);
        SaveSlotInfo newer = service.saveGame("Zapis B", state2);

        Files.setLastModifiedTime(older.filePath(), FileTime.from(Instant.parse("2026-01-01T10:00:00Z")));
        Files.setLastModifiedTime(newer.filePath(), FileTime.from(Instant.parse("2026-01-02T10:00:00Z")));

        List<SaveSlotInfo> saves = service.listSaves();
        assertEquals(2, saves.size());
        assertEquals("Zapis_B", saves.get(0).slotName());
        assertEquals("Zapis_A", saves.get(1).slotName());

        assertTrue(service.deleteSave("Zapis_A"));
        assertFalse(service.deleteSave("Zapis_A"));
        assertEquals(1, service.listSaves().size());
    }

    @Test
    void shouldRejectPathTraversalAndIllegalSlotNames() {
        GameEngine engine = new GameEngine();
        GameState state = engine.startNewGame(GameConfig.defaultConfig());
        SaveGameService service = new SaveGameService(tempDir);

        assertThrows(SaveGameException.class, () -> service.saveGame("../ucieczka", state));
        assertThrows(SaveGameException.class, () -> service.saveGame("podfolder/zapis", state));
        assertThrows(SaveGameException.class, () -> service.saveGame("podfolder\\zapis", state));
        assertThrows(SaveGameException.class, () -> service.saveGame("   ", state));
        assertThrows(SaveGameException.class, () -> service.saveGame("///***", state));
        assertThrows(SaveGameException.class, () -> service.loadGame("../tajny"));
        assertThrows(SaveGameException.class, () -> service.deleteSave("..\\tajny"));
    }

    @Test
    void shouldRejectCorruptedEmptyAndIncompatibleVersionSaveFiles() throws Exception {
        SaveGameService service = new SaveGameService(tempDir);
        GameEngine engine = new GameEngine();
        GameState state = engine.startNewGame(GameConfig.defaultConfig());
        SaveSlotInfo validInfo = service.saveGame("Bazowy", state);

        Path corruptFile = tempDir.resolve("uszkodzony" + SaveGameService.FILE_EXTENSION);
        Files.writeString(corruptFile, "{ niepoprawny json", StandardCharsets.UTF_8);
        assertThrows(SaveGameException.class, () -> service.loadGame(corruptFile));

        Path emptyFile = tempDir.resolve("pusty" + SaveGameService.FILE_EXTENSION);
        Files.writeString(emptyFile, "   ", StandardCharsets.UTF_8);
        assertThrows(SaveGameException.class, () -> service.loadGame(emptyFile));

        String validJson = Files.readString(validInfo.filePath(), StandardCharsets.UTF_8);
        String futureVersionJson = validJson.replace("\"formatVersion\": 1", "\"formatVersion\": 99");
        Path futureFile = tempDir.resolve("przyszly" + SaveGameService.FILE_EXTENSION);
        Files.writeString(futureFile, futureVersionJson, StandardCharsets.UTF_8);
        assertThrows(SaveGameException.class, () -> service.loadGame(futureFile));

        List<SaveSlotInfo> listed = service.listSaves();
        assertEquals(1, listed.size());
        assertEquals("Bazowy", listed.get(0).slotName());
    }

    @Test
    void shouldRejectIncompleteOrReferentiallyBrokenGameState() throws Exception {
        SaveGameService service = new SaveGameService(tempDir);
        GameEngine engine = new GameEngine();
        GameState state = engine.startNewGame(GameConfig.defaultConfig());
        SaveSlotInfo validInfo = service.saveGame("Wzorzec", state);
        String validJson = Files.readString(validInfo.filePath(), StandardCharsets.UTF_8);

        Path missingConfigFile = tempDir.resolve("brak_config" + SaveGameService.FILE_EXTENSION);
        String noConfigJson = "{\"formatVersion\": 1, \"saveName\": \"Test\", \"state\": {\"currentYear\": 1995}}";
        Files.writeString(missingConfigFile, noConfigJson, StandardCharsets.UTF_8);
        assertThrows(SaveGameException.class, () -> service.loadGame(missingConfigFile));

        Path brokenRefFile = tempDir.resolve("uszkodzona_ref" + SaveGameService.FILE_EXTENSION);
        String brokenTrackCityRef = validJson.replace("\"fromCityId\": \"C_STO\"", "\"fromCityId\": \"NIEISTNIEJACE_MIASTO\"");
        Files.writeString(brokenRefFile, brokenTrackCityRef, StandardCharsets.UTF_8);
        assertThrows(SaveGameException.class, () -> service.loadGame(brokenRefFile));

        assertThrows(SaveGameException.class, () -> service.loadGame("nie_ma_takiego_zapisu"));
    }
}
