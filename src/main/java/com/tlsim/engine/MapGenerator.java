package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;

import java.util.List;
import java.util.Objects;
import java.util.Random;

public class MapGenerator {
    private static final double MAP_SCALE_KM = 680.0;

    public GameState createInitialGameState(GameConfig config) {
        Objects.requireNonNull(config, "Konfiguracja gry jest wymagana.");
        GameState state = new GameState(config);
        populateInitialNetwork(state);
        return state;
    }

    public void populateInitialNetwork(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        Random random = new Random(state.getConfig().getRandomSeed());
        double conditionPenalty = switch (state.getConfig().getDifficulty()) {
            case EASY -> -6.0;
            case NORMAL -> 0.0;
            case HARD -> 8.0;
        };

        createCities(state, random);
        createInitialTracks(state, random, conditionPenalty);
        createInitialFleetAndRoutes(state, random, conditionPenalty);
    }

    private void createCities(GameState state, Random random) {
        addCity(state, "C_STO", "Stolica", 0.52, 0.44, 520_000, 68, 0.64, 2, random);
        addCity(state, "C_POR", "Portowo", 0.44, 0.14, 285_000, 78, 0.68, 2, random);
        addCity(state, "C_HUT", "Hutnica", 0.36, 0.78, 340_000, 92, 0.72, 2, random);
        addCity(state, "C_KRA", "Królewsk", 0.56, 0.80, 310_000, 62, 0.66, 2, random);
        addCity(state, "C_ZAC", "Zachodnik", 0.18, 0.46, 230_000, 58, 0.74, 1, random);
        addCity(state, "C_CEN", "Śródlądzie", 0.38, 0.50, 195_000, 64, 0.70, 1, random);
        addCity(state, "C_WSCH", "Wschodni Gród", 0.82, 0.52, 165_000, 44, 0.80, 1, random);
        addCity(state, "C_POL", "Północnik", 0.74, 0.22, 125_000, 36, 0.82, 1, random);
        addCity(state, "C_GOR", "Górnikowo", 0.22, 0.70, 175_000, 84, 0.76, 1, random);
        addCity(state, "C_DOL", "Dolinowo", 0.78, 0.78, 115_000, 40, 0.84, 1, random);
    }

    private void addCity(GameState state, String id, String name, double x, double y,
                         int basePopulation, int baseIndustry, double baseRoadShare,
                         int stationLevel, Random random) {
        int popVariation = (int) Math.round(basePopulation * (random.nextDouble() * 0.10 - 0.05));
        int industryVariation = random.nextInt(9) - 4;
        double roadVariation = random.nextDouble() * 0.06 - 0.03;

        state.addCity(new City(
                id,
                name,
                x,
                y,
                basePopulation + popVariation,
                baseIndustry + industryVariation,
                baseRoadShare + roadVariation,
                stationLevel
        ));
    }

    private void createInitialTracks(GameState state, Random random, double conditionPenalty) {
        addTrack(state, "C_STO", "C_CEN", TrackSegment.TrackType.DOUBLE_TRACK, true, 68.0 - conditionPenalty, random);
        addTrack(state, "C_STO", "C_POR", TrackSegment.TrackType.DOUBLE_TRACK, true, 58.0 - conditionPenalty, random);
        addTrack(state, "C_STO", "C_KRA", TrackSegment.TrackType.DOUBLE_TRACK, true, 62.0 - conditionPenalty, random);
        addTrack(state, "C_KRA", "C_HUT", TrackSegment.TrackType.DOUBLE_TRACK, true, 54.0 - conditionPenalty, random);
        addTrack(state, "C_CEN", "C_HUT", TrackSegment.TrackType.SINGLE_TRACK, false, 48.0 - conditionPenalty, random);
        addTrack(state, "C_CEN", "C_ZAC", TrackSegment.TrackType.SINGLE_TRACK, false, 44.0 - conditionPenalty, random);
        addTrack(state, "C_HUT", "C_GOR", TrackSegment.TrackType.SINGLE_TRACK, false, 42.0 - conditionPenalty, random);
        addTrack(state, "C_STO", "C_WSCH", TrackSegment.TrackType.SINGLE_TRACK, false, 38.0 - conditionPenalty, random);
    }

    private void addTrack(GameState state, String fromId, String toId,
                          TrackSegment.TrackType type, boolean electrified,
                          double baseCondition, Random random) {
        City from = state.findCityById(fromId)
                .orElseThrow(() -> new IllegalStateException("Brak miasta: " + fromId));
        City to = state.findCityById(toId)
                .orElseThrow(() -> new IllegalStateException("Brak miasta: " + toId));

        double dx = from.getX() - to.getX();
        double dy = from.getY() - to.getY();
        double lengthKm = Math.max(35.0, Math.round(Math.hypot(dx, dy) * MAP_SCALE_KM));
        double condition = Math.max(25.0, Math.min(85.0, baseCondition + (random.nextDouble() * 10.0 - 5.0)));

        state.addTrack(new TrackSegment(
                state.nextEntityId("TRK"),
                fromId,
                toId,
                lengthKm,
                type,
                electrified,
                condition
        ));
    }

    private void createInitialFleetAndRoutes(GameState state, Random random, double conditionPenalty) {
        RollingStock regionalElectric = new RollingStock(
                state.nextEntityId("TRN"),
                "EN-57 Stary Regionalny",
                TrainType.ELECTRIC_REGIONAL,
                Math.max(40.0, 66.0 - conditionPenalty + random.nextInt(7) - 3),
                11
        );
        RollingStock regionalDiesel = new RollingStock(
                state.nextEntityId("TRN"),
                "SP-42 Spalinowy",
                TrainType.DIESEL_REGIONAL,
                Math.max(35.0, 58.0 - conditionPenalty + random.nextInt(7) - 3),
                14
        );
        RollingStock freightDiesel = new RollingStock(
                state.nextEntityId("TRN"),
                "ST-44 Towarowy",
                TrainType.DIESEL_FREIGHT,
                Math.max(35.0, 60.0 - conditionPenalty + random.nextInt(7) - 3),
                13
        );

        state.addTrain(regionalElectric);
        state.addTrain(regionalDiesel);
        state.addTrain(freightDiesel);

        TrackSegment stoKra = state.findTrackBetween("C_STO", "C_KRA").orElseThrow();
        TrackSegment kraHut = state.findTrackBetween("C_KRA", "C_HUT").orElseThrow();
        TrackSegment stoCen = state.findTrackBetween("C_STO", "C_CEN").orElseThrow();
        TrackSegment cenZac = state.findTrackBetween("C_CEN", "C_ZAC").orElseThrow();
        TrackSegment hutGor = state.findTrackBetween("C_HUT", "C_GOR").orElseThrow();

        Route passengerMain = new Route(
                state.nextEntityId("RTE"),
                "Stolica - Królewsk - Hutnica",
                TrainType.ServiceCategory.PASSENGER,
                List.of("C_STO", "C_KRA", "C_HUT"),
                List.of(stoKra.getId(), kraHut.getId()),
                28.0
        );
        passengerMain.assignTrain(regionalElectric.getId());
        regionalElectric.setAssignedRouteId(passengerMain.getId());

        Route passengerWest = new Route(
                state.nextEntityId("RTE"),
                "Stolica - Zachodnik",
                TrainType.ServiceCategory.PASSENGER,
                List.of("C_STO", "C_CEN", "C_ZAC"),
                List.of(stoCen.getId(), cenZac.getId()),
                22.0
        );
        passengerWest.assignTrain(regionalDiesel.getId());
        regionalDiesel.setAssignedRouteId(passengerWest.getId());

        Route freightBasin = new Route(
                state.nextEntityId("RTE"),
                "Zagłębie Przemysłowe",
                TrainType.ServiceCategory.FREIGHT,
                List.of("C_GOR", "C_HUT", "C_KRA"),
                List.of(hutGor.getId(), kraHut.getId()),
                42.0
        );
        freightBasin.assignTrain(freightDiesel.getId());
        freightDiesel.setAssignedRouteId(freightBasin.getId());

        state.addRoute(passengerMain);
        state.addRoute(passengerWest);
        state.addRoute(freightBasin);
    }
}
