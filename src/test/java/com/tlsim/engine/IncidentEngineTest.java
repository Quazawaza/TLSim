package com.tlsim.engine;

import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.YearReport;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IncidentEngineTest {

    @Test
    void shouldProduceDeterministicIncidentsForSameSeedAndNoneWhenDisabled() {
        MapGenerator generator = new MapGenerator();
        IncidentEngine incidentEngine = new IncidentEngine();

        GameState first = generator.createInitialGameState(GameConfig.defaultConfig());
        GameState second = generator.createInitialGameState(GameConfig.defaultConfig());

        IncidentEngine.IncidentBatchResult batch1 = incidentEngine.simulateAnnualIncidents(first);
        IncidentEngine.IncidentBatchResult batch2 = incidentEngine.simulateAnnualIncidents(second);

        assertEquals(batch1.incidents().size(), batch2.incidents().size());
        assertEquals(batch1.totalFinancialCost(), batch2.totalFinancialCost());
        assertEquals(batch1.totalCapacityPenalty(), batch2.totalCapacityPenalty(), 0.0001);

        GameConfig noIncidentsConfig = new GameConfig(
                "Zarządca",
                GameConfig.Difficulty.NORMAL,
                GameConfig.VictoryCondition.MODERNIZATION_TERM,
                1995, 15, 0.55, false, true, 42L
        );
        GameState safeState = generator.createInitialGameState(noIncidentsConfig);
        IncidentEngine.IncidentBatchResult emptyBatch = incidentEngine.simulateAnnualIncidents(safeState);

        assertTrue(emptyBatch.incidents().isEmpty());
        assertEquals(0L, emptyBatch.totalFinancialCost());
        assertEquals(0.0, emptyBatch.totalCapacityPenalty(), 0.0001);
    }

    @Test
    void shouldGenerateMoreIncidentsAndHigherCostsOnNeglectedNetworkThanWellMaintainedOne() {
        MapGenerator generator = new MapGenerator();
        IncidentEngine incidentEngine = new IncidentEngine();

        int neglectedIncidents = 0;
        long neglectedCosts = 0L;
        int maintainedIncidents = 0;
        long maintainedCosts = 0L;

        for (int seed = 1; seed <= 25; seed++) {
            GameConfig cfg = new GameConfig(
                    "Test", GameConfig.Difficulty.HARD, GameConfig.VictoryCondition.SANDBOX,
                    1995, 15, 0.55, true, true, seed
            );
            GameState neglected = generator.createInitialGameState(cfg);
            neglected.setMaintenanceLevel(GameState.MaintenanceLevel.MINIMAL);
            neglected.getTracks().forEach(t -> t.degrade(30.0));
            neglected.getFleet().forEach(t -> t.degrade(30.0));

            GameState maintained = generator.createInitialGameState(cfg);
            maintained.setMaintenanceLevel(GameState.MaintenanceLevel.PREVENTIVE);
            maintained.getTracks().forEach(t -> t.repair(100.0));
            maintained.getFleet().forEach(t -> t.service(100.0));

            IncidentEngine.IncidentBatchResult negRes = incidentEngine.simulateAnnualIncidents(neglected, new Random(seed * 97L));
            IncidentEngine.IncidentBatchResult mntRes = incidentEngine.simulateAnnualIncidents(maintained, new Random(seed * 97L));

            neglectedIncidents += negRes.incidents().size();
            neglectedCosts += negRes.totalFinancialCost();
            maintainedIncidents += mntRes.incidents().size();
            maintainedCosts += mntRes.totalFinancialCost();
        }

        assertTrue(neglectedIncidents > maintainedIncidents);
        assertTrue(neglectedCosts > maintainedCosts);
    }

    @Test
    void shouldIntegrateIncidentsAndPreventiveActionsIntoAnnualGameEngineCycle() {
        GameEngine engine = new GameEngine();
        GameConfig config = new GameConfig(
                "Zarządca",
                GameConfig.Difficulty.HARD,
                GameConfig.VictoryCondition.SANDBOX,
                1995, 15, 0.55, true, true, 7L
        );
        GameState state = engine.startNewGame(config);
        state.setMaintenanceLevel(GameState.MaintenanceLevel.MINIMAL);
        for (TrackSegment track : state.getTracks()) {
            track.degrade(35.0);
        }

        int trustBefore = state.getMinistryTrust();
        int totalRecordedIncidents = 0;
        long totalRecordedIncidentCosts = 0L;

        for (int year = 0; year < 4 && !state.isGameOver(); year++) {
            YearReport report = engine.advanceYear(state);
            totalRecordedIncidents += report.getIncidentsCount();
            totalRecordedIncidentCosts += report.getIncidentCosts();
        }

        assertTrue(totalRecordedIncidents > 0);
        assertEquals(totalRecordedIncidents, state.getIncidents().size());
        assertTrue(totalRecordedIncidentCosts > 0);
        assertTrue(state.getMinistryTrust() < trustBefore);

        if (!state.isGameOver()) {
            engine.setMaintenanceLevel(state, GameState.MaintenanceLevel.PREVENTIVE);
            assertEquals(GameState.MaintenanceLevel.PREVENTIVE, state.getMaintenanceLevel());
            state.adjustBudget(20_000_000L);
            long inspectionCost = engine.performNetworkPreventiveInspection(state);
            assertTrue(inspectionCost > 0);
        }
    }
}
