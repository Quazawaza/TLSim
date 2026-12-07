package com.tlsim.engine;

import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.MinistryGoal;
import com.tlsim.model.Tender;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;
import com.tlsim.model.YearReport;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenderAndInstitutionsIntegrationTest {

    @Test
    void shouldGenerateTendersAcceptBidsAndApplyRewardsOrRefunds() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());
        TenderService tenderService = new TenderService();

        List<Tender> created = tenderService.generateAnnualTenders(state);
        assertEquals(3, created.size());

        Tender trainTender = state.getTenders().stream()
                .filter(t -> t.getType() == Tender.TenderType.ROLLING_STOCK_DISCOUNT)
                .findFirst().orElseThrow();
        Tender contractTender = state.getTenders().stream()
                .filter(t -> t.getType() == Tender.TenderType.PUBLIC_SERVICE_CONTRACT)
                .findFirst().orElseThrow();

        int fleetBefore = state.getFleet().size();
        tenderService.submitBid(state, trainTender.getId());
        assertTrue(trainTender.isBidSubmitted());
        assertThrows(IllegalStateException.class, () -> tenderService.submitBid(state, trainTender.getId()));

        TenderService.TenderResolutionResult wonResult = tenderService.resolveAnnualTenders(state, new Random() {
            @Override
            public double nextDouble() {
                return 0.01;
            }
        });
        assertEquals(1, wonResult.wonCount());
        assertEquals(Tender.TenderStatus.WON, trainTender.getStatus());
        assertEquals(fleetBefore + 1, state.getFleet().size());

        tenderService.submitBid(state, contractTender.getId());
        TenderService.TenderResolutionResult lostResult = tenderService.resolveAnnualTenders(state, new Random() {
            @Override
            public double nextDouble() {
                return 0.99;
            }
        });
        assertEquals(1, lostResult.lostCount());
        assertEquals(Tender.TenderStatus.LOST, contractTender.getStatus());
        assertEquals(Math.round(contractTender.getBidCost() * 0.85), lostResult.budgetAdjustment());
    }

    @Test
    void shouldExpireUnbidTendersPastExpirationYear() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());
        TenderService tenderService = new TenderService();
        tenderService.generateAnnualTenders(state);

        state.setCurrentYear(state.getCurrentYear() + 2);
        TenderService.TenderResolutionResult result = tenderService.resolveAnnualTenders(state);

        assertEquals(3, result.expiredCount());
        assertTrue(state.getTenders().stream().allMatch(t -> t.getStatus() == Tender.TenderStatus.EXPIRED));
    }

    @Test
    void shouldIntegrateMinistryResearchAndTendersAcrossMultiYearGameEngineCycle() {
        GameEngine engine = new GameEngine();
        GameConfig config = new GameConfig(
                "Zarządca",
                GameConfig.Difficulty.EASY,
                GameConfig.VictoryCondition.SANDBOX,
                1995, 15, 0.55, false, true, 123L
        );
        GameState state = engine.startNewGame(config);

        assertEquals(7, state.getTechnologies().size());
        assertNotNull(state.getActiveMinistryGoal());
        assertFalse(state.getTenders().isEmpty());

        engine.startTechnologyResearch(state, ResearchService.TECH_EFFICIENT_TRACTION);
        Tender openTender = state.getTenders().stream().filter(Tender::isOpen).findFirst().orElseThrow();
        engine.submitTenderBid(state, openTender.getId());

        YearReport year1 = engine.advanceYear(state);
        assertTrue(state.isTechnologyUnlocked(ResearchService.TECH_EFFICIENT_TRACTION));
        assertFalse(openTender.isOpen());
        assertEquals(
                year1.getStartingBudget() - year1.getInvestmentSpending() + year1.getNetOperatingResult(),
                year1.getEndingBudget()
        );

        engine.startTechnologyResearch(state, ResearchService.TECH_HEAVY_FREIGHT);
        engine.advanceYear(state);
        assertTrue(state.isTechnologyUnlocked(ResearchService.TECH_HEAVY_FREIGHT));
        assertNotNull(engine.buyTrain(state, TrainType.ELECTRIC_HEAVY_FREIGHT, "Ciężki 01"));

        MinistryGoal.GovernmentVision visionBeforeElection = state.getGovernmentVision();
        while (state.getCurrentYear() < 1999) {
            engine.advanceYear(state);
        }
        assertTrue(state.getCurrentYear() >= 1999);
        assertNotNull(state.getActiveMinistryGoal());
        assertTrue(state.getGovernmentVision() != visionBeforeElection);

        TrackSegment built = engine.buildTrack(state, "C_POR", "C_POL", TrackSegment.TrackType.SINGLE_TRACK, true);
        assertNotNull(built);
    }
}
