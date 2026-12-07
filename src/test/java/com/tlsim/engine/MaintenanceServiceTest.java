package com.tlsim.engine;

import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Technology;
import com.tlsim.model.TrackSegment;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaintenanceServiceTest {

    @Test
    void shouldScaleWearWithTrafficLoadAgeAndMaintenanceLevel() {
        MapGenerator generator = new MapGenerator();
        MaintenanceService maintenanceService = new MaintenanceService();

        GameState minimalState = generator.createInitialGameState(GameConfig.defaultConfig());
        minimalState.setMaintenanceLevel(GameState.MaintenanceLevel.MINIMAL);

        GameState preventiveState = generator.createInitialGameState(GameConfig.defaultConfig());
        preventiveState.setMaintenanceLevel(GameState.MaintenanceLevel.PREVENTIVE);

        TrackSegment trackA = minimalState.getTracks().get(0);
        TrackSegment trackB = preventiveState.getTracks().get(0);

        double minimalWear = maintenanceService.calculateTrackAnnualWear(trackA, 4, minimalState);
        double preventiveWear = maintenanceService.calculateTrackAnnualWear(trackB, 4, preventiveState);
        double busyWear = maintenanceService.calculateTrackAnnualWear(trackA, 6, minimalState);
        double idleWear = maintenanceService.calculateTrackAnnualWear(trackA, 0, minimalState);

        assertTrue(minimalWear > preventiveWear);
        assertTrue(busyWear > idleWear);

        RollingStock trainA = minimalState.getFleet().get(0);
        RollingStock trainB = preventiveState.getFleet().get(0);
        assertTrue(maintenanceService.calculateTrainAnnualWear(trainA, true, minimalState)
                > maintenanceService.calculateTrainAnnualWear(trainB, true, preventiveState));
        assertTrue(maintenanceService.calculateTrainAnnualWear(trainA, true, minimalState)
                > maintenanceService.calculateTrainAnnualWear(trainA, false, minimalState));
    }

    @Test
    void shouldIncreaseFailureRiskForNeglectedAssetsAndReduceWithTechnology() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());
        MaintenanceService maintenanceService = new MaintenanceService();

        TrackSegment track = state.getTracks().get(0);
        track.repair(100.0);
        double healthyRisk = maintenanceService.calculateTrackFailureRisk(track, 2, state);

        track.degrade(65.0);
        double neglectedRisk = maintenanceService.calculateTrackFailureRisk(track, 2, state);
        assertTrue(neglectedRisk > healthyRisk * 2.0);

        Technology safetyTech = new Technology(
                "TECH_ETCS", "ETCS", "Redukcja ryzyka awarii",
                Technology.Category.AUTOMATION, 2_000_000, null, 1.0, 0.70, 1.0
        );
        safetyTech.unlock();
        state.addTechnology(safetyTech);

        double techReducedRisk = maintenanceService.calculateTrackFailureRisk(track, 2, state);
        assertTrue(techReducedRisk < neglectedRisk);
    }

    @Test
    void shouldPerformPreventiveInspectionAndTrackOverhaul() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());
        MaintenanceService maintenanceService = new MaintenanceService();

        double avgTrackBefore = state.getAverageTrackCondition();
        double firstTrainBefore = state.getFleet().get(0).getCondition();
        long budgetBefore = state.getBudget();

        long spent = maintenanceService.performNetworkPreventiveInspection(state);
        assertTrue(spent > 0);
        assertEquals(budgetBefore - spent, state.getBudget());
        assertTrue(state.getAverageTrackCondition() > avgTrackBefore);
        assertTrue(state.getFleet().get(0).getCondition() > firstTrainBefore);

        TrackSegment track = state.getTracks().get(0);
        track.degrade(50.0);
        track.setDamaged(true);
        maintenanceService.performPreventiveTrackOverhaul(state, track.getId());
        assertEquals(100.0, track.getCondition(), 0.001);
        assertFalse(track.isDamaged());
    }

    @Test
    void shouldReportCriticalAssetWarningsAfterAnnualWear() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());
        state.getTracks().get(0).degrade(40.0);
        state.getFleet().get(0).degrade(30.0);

        MaintenanceService maintenanceService = new MaintenanceService();
        MaintenanceService.MaintenanceSummary summary = maintenanceService.applyAnnualWear(state);

        assertEquals(state.getTracks().size(), summary.degradedTracks());
        assertTrue(summary.criticalTracks() >= 1);
        assertTrue(summary.criticalTrains() >= 1);
        assertTrue(summary.networkFailureRisk() > 0.0);
        assertFalse(summary.warnings().isEmpty());
    }
}
