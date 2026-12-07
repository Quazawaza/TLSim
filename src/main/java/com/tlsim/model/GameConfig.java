package com.tlsim.model;

import java.util.Objects;

public class GameConfig {
    public enum Difficulty {
        EASY("Łatwy", 25_000_000, 1.25, 0.75, 0.80, -3_000_000),
        NORMAL("Normalny", 16_000_000, 1.00, 1.00, 1.00, -1_500_000),
        HARD("Trudny", 10_000_000, 0.80, 1.25, 1.25, 0);

        private final String displayName;
        private final long startingBudget;
        private final double subsidyMultiplier;
        private final double costMultiplier;
        private final double incidentRiskMultiplier;
        private final long bankruptcyThreshold;

        Difficulty(String displayName, long startingBudget, double subsidyMultiplier,
                   double costMultiplier, double incidentRiskMultiplier, long bankruptcyThreshold) {
            this.displayName = displayName;
            this.startingBudget = startingBudget;
            this.subsidyMultiplier = subsidyMultiplier;
            this.costMultiplier = costMultiplier;
            this.incidentRiskMultiplier = incidentRiskMultiplier;
            this.bankruptcyThreshold = bankruptcyThreshold;
        }

        public String getDisplayName() {
            return displayName;
        }

        public long getStartingBudget() {
            return startingBudget;
        }

        public double getSubsidyMultiplier() {
            return subsidyMultiplier;
        }

        public double getCostMultiplier() {
            return costMultiplier;
        }

        public double getIncidentRiskMultiplier() {
            return incidentRiskMultiplier;
        }

        public long getBankruptcyThreshold() {
            return bankruptcyThreshold;
        }
    }

    public enum VictoryCondition {
        MODERNIZATION_TERM("Kadencja modernizacyjna", "Przetrwaj i rozwiń sieć do docelowego roku z wysokim zaufaniem."),
        RAIL_DOMINANCE("Dominacja kolei", "Osiągnij docelowy udział kolei w transporcie krajowym."),
        GREEN_NETWORK("Nowoczesna sieć", "Zelektryfikuj i zmodernizuj większość kluczowych linii kolejowych."),
        SANDBOX("Tryb swobodny", "Gra bez warunku końca czasowego — skup się na optymalizacji sieci.");

        private final String displayName;
        private final String description;

        VictoryCondition(String displayName, String description) {
            this.displayName = displayName;
            this.description = description;
        }

        public String getDisplayName() {
            return displayName;
        }

        public String getDescription() {
            return description;
        }
    }

    public static final int DEFAULT_START_YEAR = 1995;

    private String playerName;
    private Difficulty difficulty;
    private VictoryCondition victoryCondition;
    private int startYear;
    private int targetYears;
    private double targetRailShare;
    private boolean randomIncidentsEnabled;
    private boolean politicalShiftsEnabled;
    private long randomSeed;

    public GameConfig(String playerName, Difficulty difficulty, VictoryCondition victoryCondition,
                      int startYear, int targetYears, double targetRailShare,
                      boolean randomIncidentsEnabled, boolean politicalShiftsEnabled, long randomSeed) {
        this.playerName = (playerName == null || playerName.isBlank()) ? "Zarządca" : playerName.trim();
        this.difficulty = Objects.requireNonNull(difficulty, "Poziom trudności jest wymagany.");
        this.victoryCondition = Objects.requireNonNull(victoryCondition, "Warunek końca gry jest wymagany.");
        this.startYear = Math.max(1950, startYear);
        this.targetYears = Math.max(5, Math.min(50, targetYears));
        this.targetRailShare = Math.max(0.30, Math.min(0.85, targetRailShare));
        this.randomIncidentsEnabled = randomIncidentsEnabled;
        this.politicalShiftsEnabled = politicalShiftsEnabled;
        this.randomSeed = randomSeed;
    }

    public static GameConfig defaultConfig() {
        return new GameConfig(
                "Zarządca",
                Difficulty.NORMAL,
                VictoryCondition.MODERNIZATION_TERM,
                DEFAULT_START_YEAR,
                15,
                0.55,
                true,
                true,
                42L
        );
    }

    public int getTargetEndYear() {
        return startYear + targetYears;
    }

    public String getPlayerName() {
        return playerName;
    }

    public Difficulty getDifficulty() {
        return difficulty;
    }

    public VictoryCondition getVictoryCondition() {
        return victoryCondition;
    }

    public int getStartYear() {
        return startYear;
    }

    public int getTargetYears() {
        return targetYears;
    }

    public double getTargetRailShare() {
        return targetRailShare;
    }

    public boolean isRandomIncidentsEnabled() {
        return randomIncidentsEnabled;
    }

    public boolean isPoliticalShiftsEnabled() {
        return politicalShiftsEnabled;
    }

    public long getRandomSeed() {
        return randomSeed;
    }
}
