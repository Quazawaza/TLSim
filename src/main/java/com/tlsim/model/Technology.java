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
    private String prerequisiteId;
    private boolean unlocked;
    private double maintenanceCostMultiplier;
    private double failureRiskMultiplier;
    private double revenueMultiplier;

    public Technology(String id, String name, String description, Category category,
                      long researchCost, String prerequisiteId,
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
        this.prerequisiteId = prerequisiteId;
        this.unlocked = false;
        this.maintenanceCostMultiplier = maintenanceCostMultiplier > 0 ? maintenanceCostMultiplier : 1.0;
        this.failureRiskMultiplier = failureRiskMultiplier > 0 ? failureRiskMultiplier : 1.0;
        this.revenueMultiplier = revenueMultiplier > 0 ? revenueMultiplier : 1.0;
    }

    public boolean hasPrerequisite() {
        return prerequisiteId != null && !prerequisiteId.isBlank();
    }

    public void unlock() {
        this.unlocked = true;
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

    public String getPrerequisiteId() {
        return prerequisiteId;
    }

    public boolean isUnlocked() {
        return unlocked;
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
