package com.tlsim.model;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameStateAndConfigTest {

    @Test
    void gameConfigShouldProvideSensibleDefaultsAndTargetYear() {
        GameConfig config = GameConfig.defaultConfig();
        assertEquals(GameConfig.Difficulty.NORMAL, config.getDifficulty());
        assertEquals(GameConfig.DEFAULT_START_YEAR + 15, config.getTargetEndYear());
        assertTrue(config.isRandomIncidentsEnabled());
        assertTrue(config.isPoliticalShiftsEnabled());
    }

    @Test
    void gameStateShouldAggregateMetricsManageBudgetAndClampTrust() {
        GameState state = new GameState(GameConfig.defaultConfig());

        assertEquals(16_000_000, state.getBudget());
        assertEquals("TR_1", state.nextEntityId("tr"));
        assertEquals("TR_2", state.nextEntityId("tr"));

        state.spendForInvestment(2_500_000);
        assertEquals(13_500_000, state.getBudget());
        assertEquals(2_500_000, state.getCurrentYearInvestmentSpending());

        assertThrows(IllegalStateException.class, () -> state.spendForInvestment(50_000_000));

        state.adjustMinistryTrust(80);
        assertEquals(100, state.getMinistryTrust());
        state.adjustMinistryTrust(-150);
        assertEquals(0, state.getMinistryTrust());

        City c1 = new City("C1", "Kraków", 0.4, 0.8, 150_000, 55, 0.60, 1);
        City c2 = new City("C2", "Katowice", 0.3, 0.75, 180_000, 85, 0.80, 1);
        state.addCity(c1);
        state.addCity(c2);
        assertEquals(0.30, state.getAverageRailShare(), 0.0001);

        TrackSegment t1 = new TrackSegment("T1", "C1", "C2", 75.0, TrackSegment.TrackType.DOUBLE_TRACK, true, 80.0);
        TrackSegment t2 = new TrackSegment("T2", "C2", "C3", 90.0, TrackSegment.TrackType.SINGLE_TRACK, false, 60.0);
        state.addTrack(t1);
        state.addTrack(t2);
        assertEquals(70.0, state.getAverageTrackCondition(), 0.0001);
        assertEquals(0.50, state.getElectrificationRatio(), 0.0001);
        assertTrue(state.findTrackBetween("C2", "C1").isPresent());

        Technology diag = new Technology("TECH_DIAG", "Diagnostyka", "Opis",
                Technology.Category.MAINTENANCE, 1_000_000, null, 0.85, 0.90, 1.0);
        state.addTechnology(diag);
        assertFalse(state.isTechnologyUnlocked("TECH_DIAG"));
        assertEquals(1.0, state.getMaintenanceCostMultiplier(), 0.0001);

        diag.unlock();
        assertTrue(state.isTechnologyUnlocked("TECH_DIAG"));
        assertEquals(0.85, state.getMaintenanceCostMultiplier(), 0.0001);
        assertEquals(0.90, state.getFailureRiskMultiplier(), 0.0001);

        state.finishGame(GameState.GameStatus.VICTORY, "Sieć zmodernizowana.");
        assertTrue(state.isGameOver());
        assertEquals(GameState.GameStatus.VICTORY, state.getStatus());
    }

    @Test
    void gameStateShouldSerializeAndDeserializeCleanlyWithGson() {
        GameState state = new GameState(GameConfig.defaultConfig());
        state.addCity(new City("C1", "Gdańsk", 0.45, 0.15, 210_000, 70, 0.65, 2));
        state.addCity(new City("C2", "Bydgoszcz", 0.42, 0.35, 140_000, 50, 0.72, 1));
        state.addTrack(new TrackSegment("T1", "C1", "C2", 165.0, TrackSegment.TrackType.DOUBLE_TRACK, true, 78.0));
        state.addTrain(new RollingStock("TR1", "Baltic 1", TrainType.ELECTRIC_REGIONAL, 92.0, 1));
        state.addRoute(new Route("R1", "Północ-Centrum", TrainType.ServiceCategory.PASSENGER,
                List.of("C1", "C2"), List.of("T1"), 35.0));

        Gson gson = new Gson();
        String json = gson.toJson(state);
        GameState restored = gson.fromJson(json, GameState.class);

        assertEquals(state.getCurrentYear(), restored.getCurrentYear());
        assertEquals(state.getBudget(), restored.getBudget());
        assertEquals(2, restored.getCities().size());
        assertEquals(1, restored.getTracks().size());
        assertEquals(1, restored.getFleet().size());
        assertEquals(1, restored.getRoutes().size());
        assertEquals("Gdańsk", restored.findCityById("C1").orElseThrow().getName());
    }
}
