package com.tlsim.model;

import java.util.Objects;

public class TrackSegment {
    public enum TrackType {
        SINGLE_TRACK("Linia jednotorowa", 4, 80, 120_000, 3_000),
        DOUBLE_TRACK("Linia dwutorowa", 10, 140, 260_000, 6_500),
        HIGH_SPEED("Kolej Dużych Prędkości", 16, 250, 550_000, 14_000);

        private final String displayName;
        private final int baseCapacity;
        private final int maxSpeedKmh;
        private final long buildCostPerKm;
        private final long maintenanceCostPerKm;

        TrackType(String displayName, int baseCapacity, int maxSpeedKmh,
                  long buildCostPerKm, long maintenanceCostPerKm) {
            this.displayName = displayName;
            this.baseCapacity = baseCapacity;
            this.maxSpeedKmh = maxSpeedKmh;
            this.buildCostPerKm = buildCostPerKm;
            this.maintenanceCostPerKm = maintenanceCostPerKm;
        }

        public String getDisplayName() {
            return displayName;
        }

        public int getBaseCapacity() {
            return baseCapacity;
        }

        public int getMaxSpeedKmh() {
            return maxSpeedKmh;
        }

        public long getBuildCostPerKm() {
            return buildCostPerKm;
        }

        public long getMaintenanceCostPerKm() {
            return maintenanceCostPerKm;
        }
    }

    private String id;
    private String fromCityId;
    private String toCityId;
    private double lengthKm;
    private TrackType trackType;
    private boolean electrified;
    private double condition;
    private boolean damaged;

    public TrackSegment(String id, String fromCityId, String toCityId, double lengthKm,
                        TrackType trackType, boolean electrified, double condition) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identyfikator odcinka toru nie może być pusty.");
        }
        if (fromCityId == null || fromCityId.isBlank() || toCityId == null || toCityId.isBlank()) {
            throw new IllegalArgumentException("Odcinek toru musi łączyć dwa miasta.");
        }
        if (fromCityId.equals(toCityId)) {
            throw new IllegalArgumentException("Odcinek toru nie może łączyć miasta z samym sobą.");
        }
        if (lengthKm <= 0) {
            throw new IllegalArgumentException("Długość odcinka musi być dodatnia.");
        }
        this.id = id;
        this.fromCityId = fromCityId;
        this.toCityId = toCityId;
        this.lengthKm = lengthKm;
        this.trackType = Objects.requireNonNull(trackType, "Typ toru jest wymagany.");
        this.electrified = electrified;
        this.condition = clamp(condition, 0.0, 100.0);
        this.damaged = false;
    }

    public boolean connects(String cityA, String cityB) {
        return (fromCityId.equals(cityA) && toCityId.equals(cityB))
                || (fromCityId.equals(cityB) && toCityId.equals(cityA));
    }

    public boolean involvesCity(String cityId) {
        return fromCityId.equals(cityId) || toCityId.equals(cityId);
    }

    public String getOtherCityId(String cityId) {
        if (fromCityId.equals(cityId)) {
            return toCityId;
        }
        if (toCityId.equals(cityId)) {
            return fromCityId;
        }
        throw new IllegalArgumentException("Miasto " + cityId + " nie należy do odcinka " + id);
    }

    public int getEffectiveCapacity() {
        double conditionFactor = 0.25 + 0.75 * (condition / 100.0);
        double damageFactor = damaged ? 0.4 : 1.0;
        return Math.max(1, (int) Math.floor(trackType.getBaseCapacity() * conditionFactor * damageFactor));
    }

    public long getAnnualMaintenanceCost() {
        double base = lengthKm * trackType.getMaintenanceCostPerKm();
        double electricFactor = electrified ? 1.15 : 1.0;
        return Math.round(base * electricFactor);
    }

    public void degrade(double amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Wartość zużycia nie może być ujemna.");
        }
        this.condition = clamp(this.condition - amount, 0.0, 100.0);
    }

    public void repair(double amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Wartość naprawy nie może być ujemna.");
        }
        this.condition = clamp(this.condition + amount, 0.0, 100.0);
        if (this.condition >= 50.0) {
            this.damaged = false;
        }
    }

    public void upgradeTo(TrackType newType) {
        Objects.requireNonNull(newType, "Nowy typ toru jest wymagany.");
        if (newType.ordinal() <= this.trackType.ordinal()) {
            throw new IllegalStateException("Nowy typ toru musi być wyższy od obecnego.");
        }
        this.trackType = newType;
        if (newType == TrackType.HIGH_SPEED) {
            this.electrified = true;
        }
        this.condition = Math.max(this.condition, 85.0);
        this.damaged = false;
    }

    public void electrify() {
        this.electrified = true;
    }

    public void setDamaged(boolean damaged) {
        this.damaged = damaged;
    }

    public String getId() {
        return id;
    }

    public String getFromCityId() {
        return fromCityId;
    }

    public String getToCityId() {
        return toCityId;
    }

    public double getLengthKm() {
        return lengthKm;
    }

    public TrackType getTrackType() {
        return trackType;
    }

    public boolean isElectrified() {
        return electrified;
    }

    public double getCondition() {
        return condition;
    }

    public boolean isDamaged() {
        return damaged;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TrackSegment that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
