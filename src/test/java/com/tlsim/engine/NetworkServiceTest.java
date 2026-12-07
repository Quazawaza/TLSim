package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkServiceTest {
    private NetworkService networkService;
    private GameState state;

    @BeforeEach
    void setUp() {
        networkService = new NetworkService();
        state = new GameState(GameConfig.defaultConfig());

        state.addCity(new City("A", "Miasto A", 0.1, 0.5, 200_000, 60, 0.70, 2));
        state.addCity(new City("B", "Miasto B", 0.4, 0.5, 180_000, 70, 0.70, 1));
        state.addCity(new City("C", "Miasto C", 0.7, 0.5, 220_000, 55, 0.65, 2));
        state.addCity(new City("D", "Miasto D", 0.4, 0.2, 140_000, 50, 0.75, 1));
        state.addCity(new City("E", "Miasto Odizolowane", 0.9, 0.9, 90_000, 30, 0.85, 1));

        state.addTrack(new TrackSegment("T_AB", "A", "B", 100.0, TrackSegment.TrackType.SINGLE_TRACK, false, 70.0));
        state.addTrack(new TrackSegment("T_BC", "B", "C", 100.0, TrackSegment.TrackType.DOUBLE_TRACK, true, 80.0));
        state.addTrack(new TrackSegment("T_AD", "A", "D", 140.0, TrackSegment.TrackType.DOUBLE_TRACK, true, 85.0));
        state.addTrack(new TrackSegment("T_DC", "D", "C", 140.0, TrackSegment.TrackType.DOUBLE_TRACK, true, 85.0));
    }

    @Test
    void shouldFindShortestPathAndRespectElectrificationConstraint() {
        Optional<NetworkService.PathResult> anyPath = networkService.findShortestPath(state, "A", "C", false);
        assertTrue(anyPath.isPresent());
        assertEquals(List.of("A", "B", "C"), anyPath.get().cityIds());
        assertEquals(200.0, anyPath.get().totalLengthKm(), 0.001);
        assertFalse(anyPath.get().fullyElectrified());
        assertEquals("T_AB", anyPath.get().bottleneckTrackId());

        Optional<NetworkService.PathResult> electrifiedPath = networkService.findShortestPath(state, "A", "C", true);
        assertTrue(electrifiedPath.isPresent());
        assertEquals(List.of("A", "D", "C"), electrifiedPath.get().cityIds());
        assertEquals(280.0, electrifiedPath.get().totalLengthKm(), 0.001);
        assertTrue(electrifiedPath.get().fullyElectrified());

        assertTrue(networkService.findShortestPath(state, "A", "E", false).isEmpty());
        assertEquals(4, networkService.countConnectedCities(state));
    }

    @Test
    void shouldValidateRouteTopologyCategoryAndElectrificationForTrain() {
        Route mixedRoute = new Route(
                "R1", "A-B-C", TrainType.ServiceCategory.PASSENGER,
                List.of("A", "B", "C"), List.of("T_AB", "T_BC"), 30.0
        );
        Route electrifiedRoute = new Route(
                "R2", "A-D-C", TrainType.ServiceCategory.PASSENGER,
                List.of("A", "D", "C"), List.of("T_AD", "T_DC"), 35.0
        );

        assertTrue(networkService.validateTrainForRoute(state, mixedRoute, TrainType.DIESEL_REGIONAL).valid());
        assertFalse(networkService.validateTrainForRoute(state, mixedRoute, TrainType.ELECTRIC_REGIONAL).valid());
        assertFalse(networkService.validateTrainForRoute(state, mixedRoute, TrainType.DIESEL_FREIGHT).valid());
        assertTrue(networkService.validateTrainForRoute(state, electrifiedRoute, TrainType.ELECTRIC_REGIONAL).valid());

        Route disconnectedRoute = new Route(
                "R3", "Błędna", TrainType.ServiceCategory.PASSENGER,
                List.of("A", "C"), List.of("T_AB"), 25.0
        );
        assertFalse(networkService.validateRoute(state, disconnectedRoute).valid());
    }

    @Test
    void shouldDetectTrackBottlenecksAndReduceEfficiencyWhenOverloaded() {
        Route route = new Route(
                "R1", "Linia A-B", TrainType.ServiceCategory.PASSENGER,
                List.of("A", "B"), List.of("T_AB"), 25.0
        );
        route.assignTrain("TR1");
        route.assignTrain("TR2");
        route.assignTrain("TR3");
        route.assignTrain("TR4");
        route.assignTrain("TR5");
        state.addRoute(route);

        TrackSegment trackAb = state.findTrackById("T_AB").orElseThrow();
        int effectiveCapacity = trackAb.getEffectiveCapacity();
        assertTrue(5 > effectiveCapacity);

        List<NetworkService.TrackUtilization> bottlenecks = networkService.findBottlenecks(state);
        assertEquals(1, bottlenecks.size());
        assertEquals("T_AB", bottlenecks.get(0).trackId());
        assertTrue(bottlenecks.get(0).overloaded());

        double efficiency = networkService.getRouteCapacityEfficiency(state, route);
        assertEquals((double) effectiveCapacity / 5.0, efficiency, 0.001);
    }

    @Test
    void shouldEstimateTravelTimeAndValidateGeneratedMapRoutes() {
        MapGenerator generator = new MapGenerator();
        GameState generated = generator.createInitialGameState(GameConfig.defaultConfig());

        for (Route route : generated.getRoutes()) {
            assertTrue(networkService.validateRoute(generated, route).valid());
            assertTrue(networkService.calculateRouteLengthKm(generated, route) > 0);
            for (String trainId : route.getAssignedTrainIds()) {
                TrainType trainType = generated.findTrainById(trainId).orElseThrow().getType();
                assertTrue(networkService.validateTrainForRoute(generated, route, trainType).valid());
                assertTrue(networkService.estimateTravelTimeHours(generated, route, trainType) > 0);
            }
        }
    }
}
