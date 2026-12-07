package com.tlsim.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NetworkAndFleetModelTest {

    @Test
    void cityShouldCalculateDemandGrowthAndStationUpgrades() {
        City city = new City("C1", "Warszawa", 0.5, 0.4, 200_000, 60, 0.70, 1);

        assertEquals(0.30, city.getRailShare(), 0.0001);
        int basePassengerDemand = city.getPassengerDemand();
        int baseFreightDemand = city.getFreightDemand();

        city.upgradeStation();
        assertEquals(2, city.getStationLevel());
        assertTrue(city.getPassengerDemand() > basePassengerDemand);

        city.applyGrowth(20_000, 10);
        assertEquals(220_000, city.getPopulation());
        assertEquals(70, city.getIndustryIndex());
        assertTrue(city.getFreightDemand() > baseFreightDemand);

        city.adjustRoadShare(-0.90);
        assertEquals(0.05, city.getRoadShare(), 0.0001);

        city.upgradeStation();
        assertFalse(city.canUpgradeStation());
        assertThrows(IllegalStateException.class, city::upgradeStation);
    }

    @Test
    void trackSegmentShouldHandleCapacityConditionAndUpgrades() {
        TrackSegment track = new TrackSegment(
                "T1", "C1", "C2", 120.0, TrackSegment.TrackType.SINGLE_TRACK, false, 100.0
        );

        assertTrue(track.connects("C1", "C2"));
        assertTrue(track.connects("C2", "C1"));
        assertEquals("C2", track.getOtherCityId("C1"));
        assertEquals(4, track.getEffectiveCapacity());

        long baseMaintenance = track.getAnnualMaintenanceCost();
        track.electrify();
        assertTrue(track.isElectrified());
        assertTrue(track.getAnnualMaintenanceCost() > baseMaintenance);

        track.degrade(60.0);
        assertEquals(40.0, track.getCondition(), 0.0001);
        track.setDamaged(true);
        assertEquals(1, track.getEffectiveCapacity());

        track.repair(40.0);
        assertEquals(80.0, track.getCondition(), 0.0001);
        assertFalse(track.isDamaged());

        track.upgradeTo(TrackSegment.TrackType.HIGH_SPEED);
        assertEquals(TrackSegment.TrackType.HIGH_SPEED, track.getTrackType());
        assertTrue(track.isElectrified());
        assertTrue(track.getCondition() >= 85.0);
        assertThrows(IllegalStateException.class, () -> track.upgradeTo(TrackSegment.TrackType.DOUBLE_TRACK));
    }

    @Test
    void trackSegmentShouldRejectInvalidEndpoints() {
        assertThrows(IllegalArgumentException.class, () ->
                new TrackSegment("T1", "C1", "C1", 50.0, TrackSegment.TrackType.SINGLE_TRACK, false, 80.0));
        assertThrows(IllegalArgumentException.class, () ->
                new TrackSegment("T2", "C1", "C2", 0.0, TrackSegment.TrackType.SINGLE_TRACK, false, 80.0));
    }

    @Test
    void rollingStockShouldReflectConditionAndAgeInReliabilityAndResaleValue() {
        RollingStock train = new RollingStock("TR1", "Skład 01", TrainType.ELECTRIC_REGIONAL, 100.0, 0);

        assertFalse(train.isAssigned());
        double freshReliability = train.getEffectiveReliability();
        long freshResale = train.getResaleValue();

        train.degrade(40.0);
        train.incrementAge();
        train.incrementAge();

        assertEquals(60.0, train.getCondition(), 0.0001);
        assertEquals(2, train.getAgeYears());
        assertTrue(train.getEffectiveReliability() < freshReliability);
        assertTrue(train.getResaleValue() < freshResale);

        train.service(50.0);
        assertEquals(100.0, train.getCondition(), 0.0001);
    }

    @Test
    void routeShouldValidateTopologyAndManageAssignedTrains() {
        Route route = new Route(
                "R1",
                "Ekspres Północ",
                TrainType.ServiceCategory.PASSENGER,
                List.of("C1", "C2", "C3"),
                List.of("T1", "T2"),
                45.0
        );

        assertEquals("C1", route.getOriginCityId());
        assertEquals("C3", route.getDestinationCityId());
        assertEquals(3, route.getStopCount());
        assertTrue(route.assignTrain("TR1"));
        assertFalse(route.assignTrain("TR1"));
        assertEquals(1, route.getAssignedTrainIds().size());
        assertTrue(route.unassignTrain("TR1"));
        assertTrue(route.getAssignedTrainIds().isEmpty());

        assertThrows(IllegalArgumentException.class, () ->
                new Route("R2", "Błędna", TrainType.ServiceCategory.FREIGHT,
                        List.of("C1", "C2"), List.of("T1", "T2"), 30.0));
    }
}
