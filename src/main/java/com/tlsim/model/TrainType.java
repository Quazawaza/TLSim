package com.tlsim.model;

public enum TrainType {
    DIESEL_REGIONAL(
            "Spalinowy Regionalny",
            ServiceCategory.PASSENGER,
            false,
            180,
            80,
            900_000,
            140_000,
            0.78,
            null
    ),
    ELECTRIC_REGIONAL(
            "Elektryczny Regionalny",
            ServiceCategory.PASSENGER,
            true,
            320,
            120,
            1_800_000,
            180_000,
            0.88,
            null
    ),
    INTERCITY_EXPRESS(
            "Ekspres InterCity",
            ServiceCategory.PASSENGER,
            true,
            450,
            160,
            3_200_000,
            290_000,
            0.92,
            "TECH_INTERCITY"
    ),
    HIGH_SPEED_EMU(
            "Skład Dużych Prędkości",
            ServiceCategory.PASSENGER,
            true,
            620,
            250,
            5_500_000,
            460_000,
            0.96,
            "TECH_HIGH_SPEED"
    ),
    DIESEL_FREIGHT(
            "Towarowy Spalinowy",
            ServiceCategory.FREIGHT,
            false,
            800,
            70,
            1_200_000,
            170_000,
            0.80,
            null
    ),
    ELECTRIC_HEAVY_FREIGHT(
            "Ciężki Towarowy Elektryczny",
            ServiceCategory.FREIGHT,
            true,
            1_500,
            100,
            2_600_000,
            240_000,
            0.91,
            "TECH_HEAVY_FREIGHT"
    );

    public enum ServiceCategory {
        PASSENGER("Pasażerski"),
        FREIGHT("Towarowy");

        private final String displayName;

        ServiceCategory(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    private final String displayName;
    private final ServiceCategory category;
    private final boolean electric;
    private final int capacity;
    private final int maxSpeedKmh;
    private final long purchaseCost;
    private final long annualOperatingCost;
    private final double baseReliability;
    private final String requiredTechnologyId;

    TrainType(String displayName, ServiceCategory category, boolean electric, int capacity,
              int maxSpeedKmh, long purchaseCost, long annualOperatingCost,
              double baseReliability, String requiredTechnologyId) {
        this.displayName = displayName;
        this.category = category;
        this.electric = electric;
        this.capacity = capacity;
        this.maxSpeedKmh = maxSpeedKmh;
        this.purchaseCost = purchaseCost;
        this.annualOperatingCost = annualOperatingCost;
        this.baseReliability = baseReliability;
        this.requiredTechnologyId = requiredTechnologyId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public ServiceCategory getCategory() {
        return category;
    }

    public boolean isElectric() {
        return electric;
    }

    public int getCapacity() {
        return capacity;
    }

    public int getMaxSpeedKmh() {
        return maxSpeedKmh;
    }

    public long getPurchaseCost() {
        return purchaseCost;
    }

    public long getAnnualOperatingCost() {
        return annualOperatingCost;
    }

    public double getBaseReliability() {
        return baseReliability;
    }

    public String getRequiredTechnologyId() {
        return requiredTechnologyId;
    }

    public boolean requiresTechnology() {
        return requiredTechnologyId != null;
    }
}
