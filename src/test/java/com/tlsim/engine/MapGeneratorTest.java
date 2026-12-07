package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MapGeneratorTest {

    @Test
    void shouldGenerateConsistentStartingNetworkWithNeglectedInfrastructureAndOutdatedFleet() {
        MapGenerator generator = new MapGenerator();
        GameState state = generator.createInitialGameState(GameConfig.defaultConfig());

        assertEquals(10, state.getCities().size());
        assertEquals(8, state.getTracks().size());
        assertEquals(3, state.getFleet().size());
        assertEquals(3, state.getRoutes().size());

        Set<String> cityIds = new HashSet<>();
        for (City city : state.getCities()) {
            assertTrue(cityIds.add(city.getId()));
            assertTrue(city.getX() >= 0.0 && city.getX() <= 1.0);
            assertTrue(city.getY() >= 0.0 && city.getY() <= 1.0);
            assertTrue(city.getRoadShare() > 0.55);
        }

        boolean hasElectrified = false;
        boolean hasNonElectrified = false;
        Set<String> undirectedPairs = new HashSet<>();
        for (TrackSegment track : state.getTracks()) {
            assertTrue(state.findCityById(track.getFromCityId()).isPresent());
            assertTrue(state.findCityById(track.getToCityId()).isPresent());
            assertNotEquals(track.getFromCityId(), track.getToCityId());
            assertTrue(track.getCondition() >= 25.0 && track.getCondition() <= 85.0);

            String pairKey = track.getFromCityId().compareTo(track.getToCityId()) < 0
                    ? track.getFromCityId() + "-" + track.getToCityId()
                    : track.getToCityId() + "-" + track.getFromCityId();
            assertTrue(undirectedPairs.add(pairKey));

            if (track.isElectrified()) {
                hasElectrified = true;
            } else {
                hasNonElectrified = true;
            }
        }
        assertTrue(hasElectrified);
        assertTrue(hasNonElectrified);

        for (RollingStock train : state.getFleet()) {
            assertTrue(train.getAgeYears() >= 10);
            assertTrue(train.getCondition() < 80.0);
            assertTrue(train.isAssigned());
            assertTrue(state.findRouteById(train.getAssignedRouteId()).isPresent());
        }

        for (Route route : state.getRoutes()) {
            assertFalse(route.getAssignedTrainIds().isEmpty());
            for (String cityId : route.getCityIds()) {
                assertTrue(state.findCityById(cityId).isPresent());
            }
            for (String trackId : route.getTrackSegmentIds()) {
                assertTrue(state.findTrackById(trackId).isPresent());
            }
        }
    }

    @Test
    void shouldBeDeterministicForSameSeedAndReflectDifficulty() {
        MapGenerator generator = new MapGenerator();

        GameState first = generator.createInitialGameState(GameConfig.defaultConfig());
        GameState second = generator.createInitialGameState(GameConfig.defaultConfig());

        assertEquals(first.getAverageTrackCondition(), second.getAverageTrackCondition(), 0.0001);
        assertEquals(first.getCities().get(0).getPopulation(), second.getCities().get(0).getPopulation());

        GameConfig easyConfig = new GameConfig(
                "Test", GameConfig.Difficulty.EASY, GameConfig.VictoryCondition.MODERNIZATION_TERM,
                1995, 15, 0.55, true, true, 42L
        );
        GameConfig hardConfig = new GameConfig(
                "Test", GameConfig.Difficulty.HARD, GameConfig.VictoryCondition.MODERNIZATION_TERM,
                1995, 15, 0.55, true, true, 42L
        );

        GameState easyState = generator.createInitialGameState(easyConfig);
        GameState hardState = generator.createInitialGameState(hardConfig);

        assertTrue(easyState.getAverageTrackCondition() > hardState.getAverageTrackCondition());
    }
}
