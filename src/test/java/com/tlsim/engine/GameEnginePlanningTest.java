package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Route;
import com.tlsim.model.Technology;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameEnginePlanningTest {
    private GameEngine engine;
    private GameState state;

    @BeforeEach
    void setUp() {
        engine = new GameEngine();
        state = engine.startNewGame(new GameConfig(
                "Zarządca",
                GameConfig.Difficulty.EASY,
                GameConfig.VictoryCondition.MODERNIZATION_TERM,
                1995, 15, 0.55, true, true, 42L
        ));
    }

    @Test
    void shouldBuildUpgradeElectrifyAndRepairTrackWithinBudget() {
        long initialBudget = state.getBudget();
        TrackSegment built = engine.buildTrack(state, "C_POR", "C_POL", TrackSegment.TrackType.SINGLE_TRACK, false);

        assertTrue(state.findTrackBetween("C_POR", "C_POL").isPresent());
        assertTrue(state.getBudget() < initialBudget);
        assertThrows(IllegalStateException.class, () ->
                engine.buildTrack(state, "C_POR", "C_POL", TrackSegment.TrackType.SINGLE_TRACK, false));

        engine.electrifyTrack(state, built.getId());
        assertTrue(built.isElectrified());
        assertThrows(IllegalStateException.class, () -> engine.electrifyTrack(state, built.getId()));

        engine.upgradeTrack(state, built.getId(), TrackSegment.TrackType.DOUBLE_TRACK);
        assertEquals(TrackSegment.TrackType.DOUBLE_TRACK, built.getTrackType());

        assertThrows(IllegalStateException.class, () ->
                engine.upgradeTrack(state, built.getId(), TrackSegment.TrackType.HIGH_SPEED));

        built.degrade(40.0);
        engine.repairTrack(state, built.getId(), 95.0);
        assertEquals(95.0, built.getCondition(), 0.001);
    }

    @Test
    void shouldUpgradeStationAndEnforceBudgetLimits() {
        City city = state.findCityById("C_ZAC").orElseThrow();
        assertEquals(1, city.getStationLevel());

        long before = state.getBudget();
        engine.upgradeStation(state, city.getId());
        assertEquals(2, city.getStationLevel());
        assertTrue(state.getBudget() < before);

        state.adjustBudget(-state.getBudget());
        assertThrows(IllegalStateException.class, () -> engine.upgradeStation(state, city.getId()));
    }

    @Test
    void shouldBuyServiceAndSellRollingStockRespectingTechnologyRequirements() {
        assertThrows(IllegalStateException.class, () ->
                engine.buyTrain(state, TrainType.INTERCITY_EXPRESS, "Ekspres 1"));

        Technology intercityTech = new Technology(
                "TECH_INTERCITY", "Tabor InterCity", "Opis",
                Technology.Category.ROLLING_STOCK, 1_000_000, null, 1.0, 1.0, 1.0
        );
        intercityTech.unlock();
        state.addTechnology(intercityTech);

        RollingStock purchased = engine.buyTrain(state, TrainType.INTERCITY_EXPRESS, "IC-01");
        assertTrue(state.findTrainById(purchased.getId()).isPresent());
        assertEquals(100.0, purchased.getCondition(), 0.001);

        purchased.degrade(35.0);
        engine.serviceTrain(state, purchased.getId(), 100.0);
        assertEquals(100.0, purchased.getCondition(), 0.001);

        long budgetBeforeSale = state.getBudget();
        long resale = engine.sellTrain(state, purchased.getId());
        assertTrue(resale > 0);
        assertEquals(budgetBeforeSale + resale, state.getBudget());
        assertTrue(state.findTrainById(purchased.getId()).isEmpty());
    }

    @Test
    void shouldCreateModifyDeleteRoutesAndValidateTrainAssignment() {
        Route electrifiedRoute = engine.createShortestRoute(
                state, "Stolica - Portowo", TrainType.ServiceCategory.PASSENGER,
                "C_STO", "C_POR", true, 32.0
        );
        Route nonElectrifiedRoute = engine.createShortestRoute(
                state, "Stolica - Wschodni Gród", TrainType.ServiceCategory.PASSENGER,
                "C_STO", "C_WSCH", false, 24.0
        );

        RollingStock electricTrain = engine.buyTrain(state, TrainType.ELECTRIC_REGIONAL, "E-1");
        assertThrows(IllegalStateException.class, () ->
                engine.assignTrainToRoute(state, electricTrain.getId(), nonElectrifiedRoute.getId()));

        engine.assignTrainToRoute(state, electricTrain.getId(), electrifiedRoute.getId());
        assertTrue(electricTrain.isAssigned());
        assertEquals(electrifiedRoute.getId(), electricTrain.getAssignedRouteId());

        engine.updateRouteTariff(state, electrifiedRoute.getId(), 30.0);
        assertEquals(30.0, electrifiedRoute.getTariffRate(), 0.001);

        engine.setRouteActive(state, electrifiedRoute.getId(), false);
        assertFalse(electrifiedRoute.isActive());

        engine.deleteRoute(state, electrifiedRoute.getId());
        assertTrue(state.findRouteById(electrifiedRoute.getId()).isEmpty());
        assertFalse(electricTrain.isAssigned());
    }

    @Test
    void shouldBlockPlanningOutsidePlanningPhase() {
        state.setPhase(GameState.GamePhase.SIMULATION);
        assertThrows(IllegalStateException.class, () ->
                engine.buyTrain(state, TrainType.DIESEL_REGIONAL, "Zablokowany"));
    }
}
