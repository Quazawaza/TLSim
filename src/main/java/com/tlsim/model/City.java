package com.tlsim.model;

import java.util.Objects;

public class City {
    public static final int MAX_STATION_LEVEL = 3;

    private String id;
    private String name;
    private double x;
    private double y;
    private int population;
    private int industryIndex;
    private double roadShare;
    private int stationLevel;

    public City(String id, String name, double x, double y, int population, int industryIndex,
                double roadShare, int stationLevel) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identyfikator miasta nie może być pusty.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Nazwa miasta nie może być pusta.");
        }
        if (population < 0) {
            throw new IllegalArgumentException("Populacja nie może być ujemna.");
        }
        this.id = id;
        this.name = name;
        this.x = clamp(x, 0.0, 1.0);
        this.y = clamp(y, 0.0, 1.0);
        this.population = population;
        this.industryIndex = clampInt(industryIndex, 0, 100);
        this.roadShare = clamp(roadShare, 0.05, 0.95);
        this.stationLevel = clampInt(stationLevel, 1, MAX_STATION_LEVEL);
    }

    public int getPassengerDemand() {
        double stationFactor = 1.0 + (stationLevel - 1) * 0.15;
        return (int) Math.round((population / 200.0) * stationFactor);
    }

    public int getFreightDemand() {
        return (int) Math.round(industryIndex * 25.0 + (population / 1000.0) * 4.0);
    }

    public double getRailShare() {
        return 1.0 - roadShare;
    }

    public void adjustRoadShare(double delta) {
        this.roadShare = clamp(this.roadShare + delta, 0.05, 0.95);
    }

    public void applyGrowth(int populationDelta, int industryDelta) {
        this.population = Math.max(1000, this.population + populationDelta);
        this.industryIndex = clampInt(this.industryIndex + industryDelta, 0, 100);
    }

    public boolean canUpgradeStation() {
        return stationLevel < MAX_STATION_LEVEL;
    }

    public void upgradeStation() {
        if (!canUpgradeStation()) {
            throw new IllegalStateException("Stacja osiągnęła maksymalny poziom rozbudowy.");
        }
        this.stationLevel++;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public double getX() {
        return x;
    }

    public double getY() {
        return y;
    }

    public int getPopulation() {
        return population;
    }

    public int getIndustryIndex() {
        return industryIndex;
    }

    public double getRoadShare() {
        return roadShare;
    }

    public int getStationLevel() {
        return stationLevel;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof City city)) {
            return false;
        }
        return Objects.equals(id, city.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
