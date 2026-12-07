package com.tlsim.model;

import java.util.Objects;

public class MinistryGoal {
    public enum GovernmentVision {
        PASSENGER_MOBILITY(
                "Mobilność obywateli",
                "Rząd stawia na rozwój połączeń pasażerskich i walkę z wykluczeniem komunikacyjnym.",
                1.10, 1.15, 1.00
        ),
        INDUSTRIAL_GROWTH(
                "Rozwój przemysłu",
                "Priorytetem jest transport towarowy wspierający przemysł ciężki i centra logistyczne.",
                1.05, 1.00, 1.20
        ),
        GREEN_TRANSITION(
                "Zielona transformacja",
                "Ministerstwo promuje elektryfikację sieci kolejowej i redukcję emisji spalin.",
                1.15, 1.05, 1.05
        ),
        FISCAL_AUSTERITY(
                "Dyscyplina budżetowa",
                "Rząd ogranicza dotacje i oczekuje wysokiej efektywności kosztowej zarządcy.",
                0.85, 1.00, 1.00
        );

        private final String displayName;
        private final String description;
        private final double subsidyMultiplier;
        private final double passengerBonusMultiplier;
        private final double freightBonusMultiplier;

        GovernmentVision(String displayName, String description, double subsidyMultiplier,
                         double passengerBonusMultiplier, double freightBonusMultiplier) {
            this.displayName = displayName;
            this.description = description;
            this.subsidyMultiplier = subsidyMultiplier;
            this.passengerBonusMultiplier = passengerBonusMultiplier;
            this.freightBonusMultiplier = freightBonusMultiplier;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }

        public double getSubsidyMultiplier() {
            return subsidyMultiplier;
        }

        public double getPassengerBonusMultiplier() {
            return passengerBonusMultiplier;
        }

        public double getFreightBonusMultiplier() {
            return freightBonusMultiplier;
        }
    }

    public enum GoalMetric {
        PASSENGERS_TRANSPORTED("Przewiezieni pasażerowie", "os."),
        FREIGHT_TONS("Przewiezione towary", "t"),
        RAIL_SHARE_PERCENT("Udział kolei w rynku", "%"),
        ELECTRIFIED_PERCENT("Elektryfikacja sieci", "%"),
        AVERAGE_TRACK_CONDITION("Średni stan infrastruktury", "%"),
        CONNECTED_CITIES("Połączone miasta", "miast");

        private final String displayName;
        private final String unit;

        GoalMetric(String displayName, String unit) {
            this.displayName = displayName;
            this.unit = unit;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getUnit() {
            return unit;
        }
    }

    private String id;
    private String title;
    private String description;
    private GoalMetric metric;
    private double targetValue;
    private double currentValue;
    private int deadlineYear;
    private long rewardBudget;
    private int trustReward;
    private int trustPenalty;
    private boolean completed;
    private boolean failed;

    public MinistryGoal(String id, String title, String description, GoalMetric metric,
                        double targetValue, int deadlineYear, long rewardBudget,
                        int trustReward, int trustPenalty) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identyfikator celu nie może być pusty.");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Tytuł celu nie może być pusty.");
        }
        if (targetValue <= 0) {
            throw new IllegalArgumentException("Wartość docelowa musi być dodatnia.");
        }
        if (rewardBudget < 0) {
            throw new IllegalArgumentException("Nagroda budżetowa nie może być ujemna.");
        }
        this.id = id;
        this.title = title;
        this.description = description == null ? "" : description;
        this.metric = Objects.requireNonNull(metric, "Metryka celu jest wymagana.");
        this.targetValue = targetValue;
        this.currentValue = 0.0;
        this.deadlineYear = deadlineYear;
        this.rewardBudget = rewardBudget;
        this.trustReward = Math.max(0, trustReward);
        this.trustPenalty = Math.max(0, trustPenalty);
        this.completed = false;
        this.failed = false;
    }

    public void updateProgress(double value) {
        this.currentValue = Math.max(0.0, value);
        if (!failed && this.currentValue >= this.targetValue) {
            this.completed = true;
        }
    }

    public void evaluateAtYear(int currentYear) {
        if (!completed && currentYear >= deadlineYear) {
            this.failed = true;
        }
    }

    public double getProgressRatio() {
        return Math.max(0.0, Math.min(1.0, currentValue / targetValue));
    }

    public boolean isActive() {
        return !completed && !failed;
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public GoalMetric getMetric() {
        return metric;
    }

    public double getTargetValue() {
        return targetValue;
    }

    public double getCurrentValue() {
        return currentValue;
    }

    public int getDeadlineYear() {
        return deadlineYear;
    }

    public long getRewardBudget() {
        return rewardBudget;
    }

    public int getTrustReward() {
        return trustReward;
    }

    public int getTrustPenalty() {
        return trustPenalty;
    }

    public boolean isCompleted() {
        return completed;
    }

    public boolean isFailed() {
        return failed;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof MinistryGoal that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
