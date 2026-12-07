package com.tlsim.model;

import java.util.Objects;

public class Incident {
    public enum IncidentType {
        TRACK_FAILURE("Awaria torowiska"),
        TRACTION_OUTAGE("Awaria sieci trakcyjnej"),
        ROLLING_STOCK_BREAKDOWN("Usterka taboru"),
        WEATHER_DISRUPTION("Ekstremalne warunki pogodowe"),
        SIGNALING_FAULT("Awaria sterowania ruchem");

        private final String displayName;

        IncidentType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public enum Severity {
        LOW("Niska", 0.08),
        MEDIUM("Średnia", 0.18),
        HIGH("Wysoka", 0.35);

        private final String displayName;
        private final double defaultCapacityPenalty;

        Severity(String displayName, double defaultCapacityPenalty) {
            this.displayName = displayName;
            this.defaultCapacityPenalty = defaultCapacityPenalty;
        }

        public String getDisplayName() {
            return displayName;
        }

        public double getDefaultCapacityPenalty() {
            return defaultCapacityPenalty;
        }
    }

    private String id;
    private int year;
    private IncidentType type;
    private Severity severity;
    private String title;
    private String description;
    private String affectedEntityId;
    private long financialCost;
    private double capacityPenalty;
    private boolean mitigated;

    public Incident(String id, int year, IncidentType type, Severity severity,
                    String title, String description, String affectedEntityId,
                    long financialCost, double capacityPenalty, boolean mitigated) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identyfikator awarii nie może być pusty.");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Tytuł awarii nie może być pusty.");
        }
        if (financialCost < 0) {
            throw new IllegalArgumentException("Koszt awarii nie może być ujemny.");
        }
        this.id = id;
        this.year = year;
        this.type = Objects.requireNonNull(type, "Typ awarii jest wymagany.");
        this.severity = Objects.requireNonNull(severity, "Waga awarii jest wymagana.");
        this.title = title;
        this.description = description == null ? "" : description;
        this.affectedEntityId = affectedEntityId;
        this.financialCost = financialCost;
        this.capacityPenalty = Math.max(0.0, Math.min(1.0, capacityPenalty));
        this.mitigated = mitigated;
    }

    public String getId() {
        return id;
    }

    public int getYear() {
        return year;
    }

    public IncidentType getType() {
        return type;
    }

    public Severity getSeverity() {
        return severity;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public String getAffectedEntityId() {
        return affectedEntityId;
    }

    public long getFinancialCost() {
        return financialCost;
    }

    public double getCapacityPenalty() {
        return capacityPenalty;
    }

    public boolean isMitigated() {
        return mitigated;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Incident incident)) {
            return false;
        }
        return Objects.equals(id, incident.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
