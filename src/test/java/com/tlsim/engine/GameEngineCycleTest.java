package com.tlsim.engine;

import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;
import com.tlsim.model.YearReport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameEngineCycleTest {

    @Test
    void shouldExecuteStepByStepPhaseTransitionsAndGenerateAccurateYearReport() {
        GameEngine engine = new GameEngine();
        GameState state = engine.startNewGame(GameConfig.defaultConfig());

        assertEquals(GameState.GamePhase.PLANNING, state.getPhase());
        int startYear = state.getCurrentYear();
        long initialBudget = state.getBudget();

        engine.buyTrain(state, TrainType.DIESEL_REGIONAL, "Nowy Spalinowy");
        long spentOnInvestments = state.getCurrentYearInvestmentSpending();
        assertTrue(spentOnInvestments > 0);

        engine.beginSimulation(state);
        assertEquals(GameState.GamePhase.SIMULATION, state.getPhase());

        YearReport report = engine.completeSimulationAndEvaluate(state);
        assertEquals(GameState.GamePhase.EVALUATION, state.getPhase());
        assertEquals(startYear, report.getYear());
        assertEquals(initialBudget, report.getStartingBudget());
        assertEquals(spentOnInvestments, report.getInvestmentSpending());
        assertEquals(state.getBudget(), report.getEndingBudget());
        assertEquals(
                initialBudget - spentOnInvestments + report.getNetOperatingResult(),
                report.getEndingBudget()
        );
        assertEquals(1, state.getYearReports().size());

        engine.startNextYear(state);
        assertEquals(GameState.GamePhase.PLANNING, state.getPhase());
        assertEquals(startYear + 1, state.getCurrentYear());
        assertEquals(0L, state.getCurrentYearInvestmentSpending());
    }

    @Test
    void shouldEnforcePhaseOrderAndDegradeAssetsOverYears() {
        GameEngine engine = new GameEngine();
        GameState state = engine.startNewGame(GameConfig.defaultConfig());

        assertThrows(IllegalStateException.class, () -> engine.completeSimulationAndEvaluate(state));
        assertThrows(IllegalStateException.class, () -> engine.startNextYear(state));

        double initialAvgCondition = state.getAverageTrackCondition();
        int initialTrainAge = state.getFleet().get(0).getAgeYears();
        double initialTrainCondition = state.getFleet().get(0).getCondition();

        YearReport year1 = engine.advanceYear(state);
        YearReport year2 = engine.advanceYear(state);

        assertEquals(1995, year1.getYear());
        assertEquals(1996, year2.getYear());
        assertEquals(1997, state.getCurrentYear());
        assertEquals(2, state.getYearReports().size());
        assertTrue(state.getAverageTrackCondition() < initialAvgCondition);

        RollingStock firstTrain = state.getFleet().get(0);
        assertEquals(initialTrainAge + 2, firstTrain.getAgeYears());
        assertTrue(firstTrain.getCondition() < initialTrainCondition);
    }

    @Test
    void shouldTriggerBankruptcyWhenBudgetFallsBelowThreshold() {
        GameEngine engine = new GameEngine();
        GameConfig hardConfig = new GameConfig(
                "Zarządca",
                GameConfig.Difficulty.HARD,
                GameConfig.VictoryCondition.MODERNIZATION_TERM,
                1995, 15, 0.55, true, true, 42L
        );
        GameState state = engine.startNewGame(hardConfig);
        state.adjustBudget(-state.getBudget() - 50_000_000L);

        YearReport report = engine.advanceYear(state);

        assertTrue(state.isGameOver());
        assertEquals(GameState.GameStatus.BANKRUPTCY, state.getStatus());
        assertFalse(report.getHighlights().isEmpty());
        assertThrows(IllegalStateException.class, () -> engine.advanceYear(state));
    }

    @Test
    void shouldTriggerVictoryWhenGreenNetworkConditionIsMet() {
        GameEngine engine = new GameEngine();
        GameConfig greenConfig = new GameConfig(
                "Zarządca",
                GameConfig.Difficulty.EASY,
                GameConfig.VictoryCondition.GREEN_NETWORK,
                1995, 15, 0.55, true, true, 42L
        );
        GameState state = engine.startNewGame(greenConfig);
        for (TrackSegment track : state.getTracks()) {
            track.electrify();
            track.repair(100.0);
        }

        engine.advanceYear(state);

        assertTrue(state.isGameOver());
        assertEquals(GameState.GameStatus.VICTORY, state.getStatus());
    }
}
