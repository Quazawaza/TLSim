package com.tlsim.model;

import java.util.Objects;

public class Technology {
    public enum Category {
        INFRASTRUCTURE("Infrastruktura"),
        ROLLING_STOCK("Tabor"),
        AUTOMATION("Automatyka i bezpieczeństwo"),
        MAINTENANCE("Diagnostyka i utrzymanie");

        private final String displayName;

        Category(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    private String id;
    private String name;
    private String description;
    private Category category;
    private long researchCost;
    private int researchYears;
    private String prerequisiteId;
    private boolean unlocked;
    private boolean inProgress;
    private int remainingYears;
    private double maintenanceCostMultiplier;
    private double failureRiskMultiplier;
    private double revenueMultiplier;

    public Technology(String id, String name, String description, Category category,
                      long researchCost, String prerequisiteId,
                      double maintenanceCostMultiplier, double failureRiskMultiplier,
                      double revenueMultiplier) {
        this(id, name, description, category, researchCost, 1, prerequisiteId,
                maintenanceCostMultiplier, failureRiskMultiplier, revenueMultiplier);
    }

    public Technology(String id, String name, String description, Category category,
                      long researchCost, int researchYears, String prerequisiteId,
                      double maintenanceCostMultiplier, double failureRiskMultiplier,
                      double revenueMultiplier) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identyfikator technologii nie może być pusty.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Nazwa technologii nie może być pusta.");
        }
        if (researchCost < 0) {
            throw new IllegalArgumentException("Koszt badań nie może być ujemny.");
        }
        this.id = id;
        this.name = name;
        this.description = description == null ? "" : description;
        this.category = Objects.requireNonNull(category, "Kategoria technologii jest wymagana.");
        this.researchCost = researchCost;
        this.researchYears = Math.max(1, researchYears);
        this.prerequisiteId = prerequisiteId;
        this.unlocked = false;
        this.inProgress = false;
        this.remainingYears = 0;
        this.maintenanceCostMultiplier = maintenanceCostMultiplier > 0 ? maintenanceCostMultiplier : 1.0;
        this.failureRiskMultiplier = failureRiskMultiplier > 0 ? failureRiskMultiplier : 1.0;
        this.revenueMultiplier = revenueMultiplier > 0 ? revenueMultiplier : 1.0;
    }

    public boolean hasPrerequisite() {
        return prerequisiteId != null && !prerequisiteId.isBlank();
    }

    public void startResearch() {
        if (unlocked) {
            throw new IllegalStateException("Technologia jest już odblokowana.");
        }
        if (inProgress) {
            throw new IllegalStateException("Badania nad tą technologią już trwają.");
        }
        this.inProgress = true;
        this.remainingYears = Math.max(1, researchYears);
    }

    public boolean advanceResearchYear() {
        if (!inProgress) {
            return false;
        }
        this.remainingYears = Math.max(0, this.remainingYears - 1);
        if (this.remainingYears == 0) {
            this.inProgress = false;
            this.unlocked = true;
            return true;
        }
        return false;
    }

    public void unlock() {
        this.unlocked = true;
        this.inProgress = false;
        this.remainingYears = 0;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public Category getCategory() {
        return category;
    }

    public long getResearchCost() {
        return researchCost;
    }

    public int getResearchYears() {
        return Math.max(1, researchYears);
    }

    public String getPrerequisiteId() {
        return prerequisiteId;
    }

    public boolean isUnlocked() {
        return unlocked;
    }

    public boolean isInProgress() {
        return inProgress;
    }

    public int getRemainingYears() {
        return remainingYears;
    }

    public double getMaintenanceCostMultiplier() {
        return maintenanceCostMultiplier;
    }

    public double getFailureRiskMultiplier() {
        return failureRiskMultiplier;
    }

    public double getRevenueMultiplier() {
        return revenueMultiplier;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Technology that)) {
            return false;
        }
        return Objects.equals(id, that.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
