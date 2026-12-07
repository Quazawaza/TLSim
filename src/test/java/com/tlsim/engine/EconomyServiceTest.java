package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EconomyServiceTest {

    @Test
    void shouldCalculateTransportRevenueCostsAndSubsidiesForStarterNetwork() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());
        EconomyService economyService = new EconomyService();

        EconomyService.AnnualEconomyResult result = economyService.simulateAnnualEconomy(state, 0.0);

        assertTrue(result.transportRevenue() > 0);
        assertTrue(result.ministrySubsidy() > 0);
        assertTrue(result.operatingCosts() > 0);
        assertTrue(result.maintenanceCosts() > 0);
        assertTrue(result.passengersTransported() > 0);
        assertTrue(result.freightTonsTransported() > 0);
    }

    @Test
    void shouldShiftModalSplitTowardRailInServedCitiesAndTowardRoadInUnservedCities() {
        EconomyService economyService = new EconomyService();
        GameState state = new GameState(GameConfig.defaultConfig());

        City servedA = new City("A", "Miasto A", 0.2, 0.5, 250_000, 65, 0.70, 2);
        City servedB = new City("B", "Miasto B", 0.5, 0.5, 220_000, 70, 0.70, 2);
        City isolated = new City("C", "Izolacja", 0.9, 0.9, 120_000, 40, 0.70, 1);
        state.addCity(servedA);
        state.addCity(servedB);
        state.addCity(isolated);

        TrackSegment track = new TrackSegment("T1", "A", "B", 110.0, TrackSegment.TrackType.DOUBLE_TRACK, true, 90.0);
        state.addTrack(track);

        RollingStock train1 = new RollingStock("TR1", "Skład 1", TrainType.ELECTRIC_REGIONAL, 95.0, 1);
        RollingStock train2 = new RollingStock("TR2", "Skład 2", TrainType.ELECTRIC_REGIONAL, 95.0, 1);
        state.addTrain(train1);
        state.addTrain(train2);

        Route route = new Route("R1", "A-B", TrainType.ServiceCategory.PASSENGER,
                List.of("A", "B"), List.of("T1"), 25.0);
        route.assignTrain(train1.getId());
        route.assignTrain(train2.getId());
        train1.setAssignedRouteId(route.getId());
        train2.setAssignedRouteId(route.getId());
        state.addRoute(route);

        double initialServedRailShare = servedA.getRailShare();
        double initialIsolatedRoadShare = isolated.getRoadShare();
        int initialServedPopulation = servedA.getPopulation();
        int initialServedIndustry = servedA.getIndustryIndex();

        economyService.simulateAnnualEconomy(state, 0.0);

        assertTrue(servedA.getRailShare() > initialServedRailShare);
        assertTrue(servedB.getRailShare() > initialServedRailShare);
        assertTrue(isolated.getRoadShare() > initialIsolatedRoadShare);
        assertTrue(servedA.getPopulation() > initialServedPopulation);
        assertTrue(servedA.getIndustryIndex() > initialServedIndustry);
    }

    @Test
    void shouldReduceRevenueUnderGlobalCapacityPenaltyAndExcessiveTariff() {
        MapGenerator generator = new MapGenerator();
        EconomyService economyService = new EconomyService();

        GameState baseline = generator.createInitialGameState(GameConfig.defaultConfig());
        EconomyService.AnnualEconomyResult normalResult = economyService.simulateAnnualEconomy(baseline, 0.0);

        GameState penalized = generator.createInitialGameState(GameConfig.defaultConfig());
        EconomyService.AnnualEconomyResult penalizedResult = economyService.simulateAnnualEconomy(penalized, 0.40);

        assertTrue(penalizedResult.passengersTransported() < normalResult.passengersTransported());
        assertTrue(penalizedResult.transportRevenue() < normalResult.transportRevenue());

        GameState overpriced = generator.createInitialGameState(GameConfig.defaultConfig());
        overpriced.getRoutes().forEach(r -> r.setTariffRate(120.0));
        EconomyService.AnnualEconomyResult overpricedResult = economyService.simulateAnnualEconomy(overpriced, 0.0);
        assertTrue(overpricedResult.passengersTransported() < normalResult.passengersTransported());
    }

    @Test
    void shouldChargeReducedOperatingCostForIdleTrains() {
        EconomyService economyService = new EconomyService();
        GameState state = new GameState(GameConfig.defaultConfig());
        RollingStock idleTrain = new RollingStock("TR1", "Postój", TrainType.DIESEL_REGIONAL, 90.0, 2);
        state.addTrain(idleTrain);

        long expectedIdleCost = Math.round(TrainType.DIESEL_REGIONAL.getAnnualOperatingCost() * 0.30);
        assertEquals(expectedIdleCost, economyService.calculateAnnualFleetOperatingCost(state));
    }
}
