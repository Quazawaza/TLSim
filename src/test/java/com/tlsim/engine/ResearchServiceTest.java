package com.tlsim.engine;

import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.Technology;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ResearchServiceTest {

    @Test
    void shouldInitializeTechTreeAndEnforcePrerequisitesAndSingleActiveProject() {
        GameState state = new GameState(GameConfig.defaultConfig());
        ResearchService researchService = new ResearchService();
        researchService.initializeTechnologies(state);

        assertEquals(7, state.getTechnologies().size());
        assertFalse(researchService.canStartResearch(state, ResearchService.TECH_INTERCITY));
        assertThrows(IllegalStateException.class, () ->
                researchService.startResearch(state, ResearchService.TECH_INTERCITY));

        assertTrue(researchService.canStartResearch(state, ResearchService.TECH_EFFICIENT_TRACTION));
        long budgetBefore = state.getBudget();
        researchService.startResearch(state, ResearchService.TECH_EFFICIENT_TRACTION);

        assertTrue(state.getBudget() < budgetBefore);
        assertTrue(researchService.getActiveResearch(state).isPresent());
        assertThrows(IllegalStateException.class, () ->
                researchService.startResearch(state, ResearchService.TECH_DIAGNOSTICS));
    }

    @Test
    void shouldCompleteMultiYearResearchAndApplyNetworkEconomyMultipliers() {
        GameState state = new GameState(GameConfig.defaultConfig());
        ResearchService researchService = new ResearchService();
        researchService.initializeTechnologies(state);

        researchService.startResearch(state, ResearchService.TECH_MODERN_SIGNALING);
        Technology signaling = state.findTechnologyById(ResearchService.TECH_MODERN_SIGNALING).orElseThrow();
        assertEquals(2, signaling.getRemainingYears());
        assertFalse(signaling.isUnlocked());

        List<String> year1Highlights = researchService.advanceAnnualResearch(state);
        assertEquals(1, signaling.getRemainingYears());
        assertFalse(signaling.isUnlocked());
        assertFalse(year1Highlights.isEmpty());

        List<String> year2Highlights = researchService.advanceAnnualResearch(state);
        assertEquals(0, signaling.getRemainingYears());
        assertTrue(signaling.isUnlocked());
        assertFalse(signaling.isInProgress());
        assertTrue(year2Highlights.get(0).contains("Odblokowano"));

        assertTrue(state.getFailureRiskMultiplier() < 0.80);
        assertTrue(state.getMaintenanceCostMultiplier() < 1.0);
        assertTrue(state.getRevenueMultiplier() > 1.0);
        assertTrue(researchService.canStartResearch(state, ResearchService.TECH_SMART_TICKETING));
    }

    @Test
    void shouldRejectResearchWhenBudgetIsInsufficient() {
        GameState state = new GameState(GameConfig.defaultConfig());
        ResearchService researchService = new ResearchService();
        researchService.initializeTechnologies(state);
        state.adjustBudget(-state.getBudget() + 500_000L);

        assertFalse(researchService.canStartResearch(state, ResearchService.TECH_DIAGNOSTICS));
        assertThrows(IllegalStateException.class, () ->
                researchService.startResearch(state, ResearchService.TECH_DIAGNOSTICS));
    }
}
