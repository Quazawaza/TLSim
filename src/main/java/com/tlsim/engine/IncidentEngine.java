package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameState;
import com.tlsim.model.Incident;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

public class IncidentEngine {
    private static final int MAX_INCIDENTS_PER_YEAR = 4;
    private static final double MAX_CAPACITY_PENALTY = 0.50;

    private final NetworkService networkService;
    private final MaintenanceService maintenanceService;

    public record IncidentBatchResult(
            List<Incident> incidents,
            long totalFinancialCost,
            double totalCapacityPenalty,
            int trustPenalty,
            List<String> highlights
    ) {
        public static IncidentBatchResult empty() {
            return new IncidentBatchResult(List.of(), 0L, 0.0, 0, List.of());
        }
    }

    public IncidentEngine(NetworkService networkService, MaintenanceService maintenanceService) {
        this.networkService = Objects.requireNonNull(networkService, "Serwis sieci jest wymagany.");
        this.maintenanceService = Objects.requireNonNull(maintenanceService, "Serwis utrzymania jest wymagany.");
    }

    public IncidentEngine() {
        NetworkService net = new NetworkService();
        this.networkService = net;
        this.maintenanceService = new MaintenanceService(net, new EconomyService(net));
    }

    public IncidentBatchResult simulateAnnualIncidents(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        long yearSeed = state.getConfig().getRandomSeed() ^ (state.getCurrentYear() * 31_337L);
        return simulateAnnualIncidents(state, new Random(yearSeed));
    }

    public IncidentBatchResult simulateAnnualIncidents(GameState state, Random random) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        Objects.requireNonNull(random, "Generator losowy jest wymagany.");

        if (!state.getConfig().isRandomIncidentsEnabled()) {
            return IncidentBatchResult.empty();
        }

        Map<String, Integer> loads = networkService.calculateTrackLoads(state);
        boolean preventiveMitigation = state.getMaintenanceLevel() == GameState.MaintenanceLevel.PREVENTIVE
                || state.getFailureRiskMultiplier() < 0.90;
        double costMultiplier = state.getConfig().getDifficulty().getCostMultiplier();

        List<Incident> occurred = new ArrayList<>();
        List<String> highlights = new ArrayList<>();
        long totalCost = 0L;
        double totalPenalty = 0.0;
        int totalTrustPenalty = 0;

        for (TrackSegment track : state.getTracks()) {
            if (occurred.size() >= MAX_INCIDENTS_PER_YEAR) {
                break;
            }
            int load = loads.getOrDefault(track.getId(), 0);
            double risk = maintenanceService.calculateTrackFailureRisk(track, load, state);
            if (random.nextDouble() < risk) {
                Incident incident = triggerTrackIncident(state, track, preventiveMitigation, costMultiplier, random);
                occurred.add(incident);
                state.addIncident(incident);
                totalCost += incident.getFinancialCost();
                totalPenalty += incident.getCapacityPenalty();
                totalTrustPenalty += severityTrustPenalty(incident.getSeverity(), incident.isMitigated());
                highlights.add(incident.getTitle() + " (" + incident.getSeverity().getDisplayName() + ")");
            }
        }

        for (RollingStock train : state.getFleet()) {
            if (occurred.size() >= MAX_INCIDENTS_PER_YEAR) {
                break;
            }
            if (!isTrainActive(state, train)) {
                continue;
            }
            double risk = maintenanceService.calculateTrainFailureRisk(train, state);
            if (random.nextDouble() < risk) {
                Incident incident = triggerTrainIncident(state, train, preventiveMitigation, costMultiplier, random);
                occurred.add(incident);
                state.addIncident(incident);
                totalCost += incident.getFinancialCost();
                totalPenalty += incident.getCapacityPenalty();
                totalTrustPenalty += severityTrustPenalty(incident.getSeverity(), incident.isMitigated());
                highlights.add(incident.getTitle() + " (" + incident.getSeverity().getDisplayName() + ")");
            }
        }

        if (occurred.size() < MAX_INCIDENTS_PER_YEAR) {
            double weatherChance = 0.09 * state.getConfig().getDifficulty().getIncidentRiskMultiplier();
            if (random.nextDouble() < weatherChance) {
                Incident weather = triggerWeatherIncident(state, preventiveMitigation, costMultiplier, random);
                occurred.add(weather);
                state.addIncident(weather);
                totalCost += weather.getFinancialCost();
                totalPenalty += weather.getCapacityPenalty();
                totalTrustPenalty += severityTrustPenalty(weather.getSeverity(), weather.isMitigated());
                highlights.add(weather.getTitle() + " (" + weather.getSeverity().getDisplayName() + ")");
            }
        }

        return new IncidentBatchResult(
                Collections.unmodifiableList(occurred),
                totalCost,
                Math.min(MAX_CAPACITY_PENALTY, totalPenalty),
                Math.min(18, totalTrustPenalty),
                Collections.unmodifiableList(highlights)
        );
    }

    private Incident triggerTrackIncident(GameState state, TrackSegment track, boolean mitigated,
                                          double costMultiplier, Random random) {
        Incident.IncidentType type = pickTrackIncidentType(track, random);
        Incident.Severity severity = determineSeverity(track.getCondition(), mitigated, random);

        double baseCost = switch (severity) {
            case LOW -> 240_000.0;
            case MEDIUM -> 520_000.0;
            case HIGH -> 950_000.0;
        };
        double mitigationFactor = mitigated ? 0.65 : 1.0;
        long cost = Math.round(baseCost * costMultiplier * mitigationFactor);
        double capacityPenalty = severity.getDefaultCapacityPenalty() * mitigationFactor * 0.65;

        double extraWear = switch (severity) {
            case LOW -> 5.0;
            case MEDIUM -> 10.0;
            case HIGH -> 16.0;
        };
        track.degrade(extraWear * mitigationFactor);
        if (severity != Incident.Severity.LOW) {
            track.setDamaged(true);
        }

        String routeLabel = formatTrackLabel(state, track);
        String title = type.getDisplayName() + ": " + routeLabel;
        String description = mitigated
                ? "Zdarzenie na odcinku " + routeLabel + " zostało częściowo ograniczone dzięki prewencji."
                : "Zaniedbanie infrastruktury na odcinku " + routeLabel + " spowodowało zakłócenia ruchu.";

        return new Incident(
                state.nextEntityId("INC"),
                state.getCurrentYear(),
                type,
                severity,
                title,
                description,
                track.getId(),
                cost,
                capacityPenalty,
                mitigated
        );
    }

    private Incident triggerTrainIncident(GameState state, RollingStock train, boolean mitigated,
                                          double costMultiplier, Random random) {
        Incident.Severity severity = determineSeverity(train.getCondition(), mitigated, random);
        double baseCost = switch (severity) {
            case LOW -> 180_000.0;
            case MEDIUM -> 400_000.0;
            case HIGH -> 760_000.0;
        };
        double mitigationFactor = mitigated ? 0.65 : 1.0;
        long cost = Math.round(baseCost * costMultiplier * mitigationFactor);
        double capacityPenalty = severity.getDefaultCapacityPenalty() * mitigationFactor * 0.55;

        double extraWear = switch (severity) {
            case LOW -> 6.0;
            case MEDIUM -> 12.0;
            case HIGH -> 18.0;
        };
        train.degrade(extraWear * mitigationFactor);

        String title = Incident.IncidentType.ROLLING_STOCK_BREAKDOWN.getDisplayName() + ": " + train.getName();
        String description = mitigated
                ? "Szybka reakcja zaplecza technicznego ograniczyła przestój składu " + train.getName() + "."
                : "Awaria składu " + train.getName() + " wymusiła kosztowną naprawę i opóźnienia kursów.";

        return new Incident(
                state.nextEntityId("INC"),
                state.getCurrentYear(),
                Incident.IncidentType.ROLLING_STOCK_BREAKDOWN,
                severity,
                title,
                description,
                train.getId(),
                cost,
                capacityPenalty,
                mitigated
        );
    }

    private Incident triggerWeatherIncident(GameState state, boolean mitigated,
                                            double costMultiplier, Random random) {
        Incident.Severity severity = random.nextDouble() < 0.35 ? Incident.Severity.HIGH : Incident.Severity.MEDIUM;
        if (mitigated && severity == Incident.Severity.HIGH) {
            severity = Incident.Severity.MEDIUM;
        }
        double mitigationFactor = mitigated ? 0.70 : 1.0;
        long cost = Math.round((severity == Incident.Severity.HIGH ? 680_000.0 : 340_000.0)
                * costMultiplier * mitigationFactor);
        double penalty = severity.getDefaultCapacityPenalty() * mitigationFactor * 0.60;

        String title = "Atak zimy i paraliż pogodowy";
        String description = mitigated
                ? "Zespoły utrzymania ograniczyły skutki trudnych warunków atmosferycznych na sieci."
                : "Silne mrozy i wichury zakłóciły ruch pociągów w całym kraju.";

        return new Incident(
                state.nextEntityId("INC"),
                state.getCurrentYear(),
                Incident.IncidentType.WEATHER_DISRUPTION,
                severity,
                title,
                description,
                null,
                cost,
                penalty,
                mitigated
        );
    }

    private Incident.IncidentType pickTrackIncidentType(TrackSegment track, Random random) {
        double roll = random.nextDouble();
        if (track.isElectrified() && roll < 0.32) {
            return Incident.IncidentType.TRACTION_OUTAGE;
        }
        if (roll < 0.65) {
            return Incident.IncidentType.TRACK_FAILURE;
        }
        return Incident.IncidentType.SIGNALING_FAULT;
    }

    private Incident.Severity determineSeverity(double condition, boolean mitigated, Random random) {
        double roll = random.nextDouble();
        if (condition < 40.0) {
            if (roll < 0.55) {
                return mitigated ? Incident.Severity.MEDIUM : Incident.Severity.HIGH;
            }
            return Incident.Severity.MEDIUM;
        }
        if (condition < 65.0) {
            if (roll < 0.25) {
                return mitigated ? Incident.Severity.MEDIUM : Incident.Severity.HIGH;
            }
            return roll < 0.75 ? Incident.Severity.MEDIUM : Incident.Severity.LOW;
        }
        return roll < 0.70 ? Incident.Severity.LOW : Incident.Severity.MEDIUM;
    }

    private int severityTrustPenalty(Incident.Severity severity, boolean mitigated) {
        int base = switch (severity) {
            case LOW -> 1;
            case MEDIUM -> 3;
            case HIGH -> 6;
        };
        return mitigated ? Math.max(1, base - 2) : base;
    }

    private String formatTrackLabel(GameState state, TrackSegment track) {
        String fromName = state.findCityById(track.getFromCityId()).map(City::getName).orElse(track.getFromCityId());
        String toName = state.findCityById(track.getToCityId()).map(City::getName).orElse(track.getToCityId());
        return fromName + " - " + toName;
    }

    private boolean isTrainActive(GameState state, RollingStock train) {
        if (!train.isAssigned()) {
            return false;
        }
        return state.findRouteById(train.getAssignedRouteId())
                .map(Route::isActive)
                .orElse(false);
    }
}
