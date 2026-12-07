package com.tlsim.engine;

import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.MinistryGoal;
import com.tlsim.model.TrackSegment;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MinistryServiceTest {

    @Test
    void shouldInitializeGoalAndRewardBudgetAndTrustWhenCompleted() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());
        MinistryService ministryService = new MinistryService();

        ministryService.initializeMinistry(state);
        assertNotNull(state.getActiveMinistryGoal());

        MinistryGoal customGoal = new MinistryGoal(
                "G_PASS",
                "Cel pasażerski",
                "Przewieź 50 000 pasażerów",
                MinistryGoal.GoalMetric.PASSENGERS_TRANSPORTED,
                50_000,
                1997,
                2_000_000,
                12,
                15
        );
        state.setActiveMinistryGoal(customGoal);
        int trustBefore = state.getMinistryTrust();

        MinistryService.MinistryEvaluationResult result = ministryService.evaluateYearMinistry(state, 58_000, 20_000);

        assertTrue(result.goalCompleted());
        assertFalse(result.goalFailed());
        assertEquals(2_000_000L, result.bonusBudget());
        assertEquals(0L, result.penaltyBudget());
        assertTrue(state.getMinistryTrust() >= trustBefore + 12);
        assertNull(state.getActiveMinistryGoal());
        assertEquals(1, state.getArchivedGoals().size());
    }

    @Test
    void shouldPenalizeTrustAndBudgetWhenGoalDeadlineIsMissed() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());
        MinistryService ministryService = new MinistryService();

        state.setCurrentYear(1997);
        MinistryGoal missedGoal = new MinistryGoal(
                "G_ELEC",
                "Elektryfikacja",
                "Zelektryfikuj 90% sieci",
                MinistryGoal.GoalMetric.ELECTRIFIED_PERCENT,
                90.0,
                1997,
                2_000_000,
                10,
                18
        );
        state.setActiveMinistryGoal(missedGoal);
        int trustBefore = state.getMinistryTrust();

        MinistryService.MinistryEvaluationResult result = ministryService.evaluateYearMinistry(state, 10_000, 10_000);

        assertFalse(result.goalCompleted());
        assertTrue(result.goalFailed());
        assertTrue(result.penaltyBudget() > 0);
        assertTrue(state.getMinistryTrust() <= trustBefore - 18);
        assertEquals(1, state.getArchivedGoals().size());
    }

    @Test
    void shouldShiftGovernmentVisionAtElectionYearWhenEnabled() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());
        MinistryService ministryService = new MinistryService();
        ministryService.initializeMinistry(state);

        MinistryGoal.GovernmentVision initialVision = state.getGovernmentVision();
        state.setCurrentYear(state.getNextElectionYear());

        List<String> announcements = ministryService.handleNewYearPolitics(state);

        assertNotEquals(initialVision, state.getGovernmentVision());
        assertFalse(announcements.isEmpty());

        GameConfig staticPolitics = new GameConfig(
                "Zarządca", GameConfig.Difficulty.NORMAL, GameConfig.VictoryCondition.SANDBOX,
                1995, 15, 0.55, true, false, 42L
        );
        GameState staticState = generator.createInitialGameState(staticPolitics);
        ministryService.initializeMinistry(staticState);
        MinistryGoal.GovernmentVision frozenVision = staticState.getGovernmentVision();
        staticState.setCurrentYear(staticState.getNextElectionYear());
        ministryService.handleNewYearPolitics(staticState);
        assertEquals(frozenVision, staticState.getGovernmentVision());
    }

    @Test
    void shouldDetectDismissalAndVictoryEndConditions() {
        MapGenerator generator = new MapGenerator();
        MinistryService ministryService = new MinistryService();

        GameState dismissedState = generator.createInitialGameState(GameConfig.defaultConfig());
        dismissedState.adjustMinistryTrust(-100);
        List<String> highlights = new ArrayList<>();
        ministryService.evaluateEndConditions(dismissedState, highlights);

        assertTrue(dismissedState.isGameOver());
        assertEquals(GameState.GameStatus.DISMISSED, dismissedState.getStatus());

        GameConfig greenConfig = new GameConfig(
                "Zarządca", GameConfig.Difficulty.EASY, GameConfig.VictoryCondition.GREEN_NETWORK,
                1995, 15, 0.55, true, true, 42L
        );
        GameState victoryState = generator.createInitialGameState(greenConfig);
        for (TrackSegment track : victoryState.getTracks()) {
            track.electrify();
            track.repair(100.0);
        }
        ministryService.evaluateEndConditions(victoryState, new ArrayList<>());
        assertEquals(GameState.GameStatus.VICTORY, victoryState.getStatus());
    }
}
