package com.tlsim.model;

import java.util.Objects;

public class RollingStock {
    private String id;
    private String name;
    private TrainType type;
    private double condition;
    private int ageYears;
    private String assignedRouteId;

    public RollingStock(String id, String name, TrainType type, double condition, int ageYears) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identyfikator taboru nie może być pusty.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Nazwa składu nie może być pusta.");
        }
        if (ageYears < 0) {
            throw new IllegalArgumentException("Wiek taboru nie może być ujemny.");
        }
        this.id = id;
        this.name = name;
        this.type = Objects.requireNonNull(type, "Typ taboru jest wymagany.");
        this.condition = clamp(condition, 0.0, 100.0);
        this.ageYears = ageYears;
        this.assignedRouteId = null;
    }

    public boolean isAssigned() {
        return assignedRouteId != null && !assignedRouteId.isBlank();
    }

    public double getEffectiveReliability() {
        double conditionFactor = 0.4 + 0.6 * (condition / 100.0);
        double agePenalty = Math.min(0.25, ageYears * 0.01);
        return clamp(type.getBaseReliability() * conditionFactor - agePenalty, 0.1, 0.99);
    }

    public long getResaleValue() {
        double ageFactor = Math.max(0.2, 1.0 - ageYears * 0.04);
        double conditionFactor = 0.35 + 0.65 * (condition / 100.0);
        return Math.round(type.getPurchaseCost() * 0.65 * ageFactor * conditionFactor);
    }

    public void degrade(double amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Wartość zużycia nie może być ujemna.");
        }
        this.condition = clamp(this.condition - amount, 0.0, 100.0);
    }

    public void service(double amount) {
        if (amount < 0) {
            throw new IllegalArgumentException("Wartość przeglądu nie może być ujemna.");
        }
        this.condition = clamp(this.condition + amount, 0.0, 100.0);
    }

    public void incrementAge() {
        this.ageYears++;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public TrainType getType() {
        return type;
    }

    public double getCondition() {
        return condition;
    }

    public int getAgeYears() {
        return ageYears;
    }

    public String getAssignedRouteId() {
        return assignedRouteId;
    }

    public void setAssignedRouteId(String assignedRouteId) {
        this.assignedRouteId = assignedRouteId;
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RollingStock that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
