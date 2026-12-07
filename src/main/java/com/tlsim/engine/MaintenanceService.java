package com.tlsim.engine;

import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class MaintenanceService {
    private static final double CRITICAL_CONDITION_THRESHOLD = 45.0;
    private static final double PREVENTIVE_TARGET_THRESHOLD = 85.0;
    private static final double TRACK_INSPECTION_GAIN = 15.0;
    private static final double TRAIN_INSPECTION_GAIN = 12.0;

    private final NetworkService networkService;
    private final EconomyService economyService;

    public record MaintenanceSummary(
            int degradedTracks,
            int criticalTracks,
            int criticalTrains,
            double networkFailureRisk,
            List<String> warnings
    ) {
    }

    public MaintenanceService(NetworkService networkService, EconomyService economyService) {
        this.networkService = Objects.requireNonNull(networkService, "Serwis sieci jest wymagany.");
        this.economyService = Objects.requireNonNull(economyService, "Serwis ekonomii jest wymagany.");
    }

    public MaintenanceService() {
        NetworkService net = new NetworkService();
        this.networkService = net;
        this.economyService = new EconomyService(net);
    }

    public double calculateTrackAnnualWear(TrackSegment track, int trafficLoad, GameState state) {
        Objects.requireNonNull(track);
        Objects.requireNonNull(state);

        double baseWear = switch (track.getTrackType()) {
            case SINGLE_TRACK -> 2.8;
            case DOUBLE_TRACK -> 2.4;
            case HIGH_SPEED -> 3.0;
        };
        double trafficWear = Math.min(8, Math.max(0, trafficLoad)) * 1.15;
        double overloadPenalty = trafficLoad > track.getEffectiveCapacity() ? 2.5 : 0.0;
        double neglectPenalty = track.getCondition() < CRITICAL_CONDITION_THRESHOLD ? 1.5 : 0.0;
        double damagePenalty = track.isDamaged() ? 2.0 : 0.0;

        double raw = (baseWear + trafficWear + overloadPenalty + neglectPenalty + damagePenalty)
                * state.getMaintenanceLevel().getWearMultiplier();
        return Math.max(0.5, raw);
    }

    public double calculateTrainAnnualWear(RollingStock train, boolean active, GameState state) {
        Objects.requireNonNull(train);
        Objects.requireNonNull(state);

        double baseWear = active ? 4.2 : 1.4;
        double ageFactor = Math.min(4.0, train.getAgeYears() * 0.18);
        double raw = (baseWear + ageFactor) * state.getMaintenanceLevel().getWearMultiplier();
        return Math.max(0.5, raw);
    }

    public double calculateTrackFailureRisk(TrackSegment track, int trafficLoad, GameState state) {
        Objects.requireNonNull(track);
        Objects.requireNonNull(state);

        double conditionDeficit = Math.max(0.0, (85.0 - track.getCondition()) / 100.0);
        double baseRisk = 0.015 + Math.pow(conditionDeficit, 1.55) * 0.55;

        if (track.isDamaged()) {
            baseRisk += 0.16;
        }
        if (trafficLoad > track.getEffectiveCapacity()) {
            baseRisk += 0.12;
        } else if (trafficLoad > 0) {
            baseRisk += Math.min(0.06, trafficLoad * 0.01);
        }

        double adjusted = baseRisk
                * state.getConfig().getDifficulty().getIncidentRiskMultiplier()
                * state.getMaintenanceLevel().getRiskMultiplier()
                * state.getFailureRiskMultiplier();
        return clamp(adjusted, 0.005, 0.90);
    }

    public double calculateTrainFailureRisk(RollingStock train, GameState state) {
        Objects.requireNonNull(train);
        Objects.requireNonNull(state);

        double reliabilityGap = 1.0 - train.getEffectiveReliability();
        double conditionDeficit = Math.max(0.0, (80.0 - train.getCondition()) / 100.0);
        double baseRisk = 0.01 + reliabilityGap * 0.28 + Math.pow(conditionDeficit, 1.4) * 0.35;

        double adjusted = baseRisk
                * state.getConfig().getDifficulty().getIncidentRiskMultiplier()
                * state.getMaintenanceLevel().getRiskMultiplier()
                * state.getFailureRiskMultiplier();
        return clamp(adjusted, 0.005, 0.85);
    }

    public double calculateNetworkFailureRisk(GameState state) {
        Objects.requireNonNull(state);
        Map<String, Integer> loads = networkService.calculateTrackLoads(state);

        double sum = 0.0;
        int count = 0;
        for (TrackSegment track : state.getTracks()) {
            sum += calculateTrackFailureRisk(track, loads.getOrDefault(track.getId(), 0), state);
            count++;
        }
        for (RollingStock train : state.getFleet()) {
            if (isTrainActive(state, train)) {
                sum += calculateTrainFailureRisk(train, state);
                count++;
            }
        }
        return count == 0 ? 0.0 : clamp(sum / count, 0.0, 1.0);
    }

    public MaintenanceSummary applyAnnualWear(GameState state) {
        Objects.requireNonNull(state);
        Map<String, Integer> loads = networkService.calculateTrackLoads(state);

        int degradedTracks = 0;
        int criticalTracks = 0;
        for (TrackSegment track : state.getTracks()) {
            int load = loads.getOrDefault(track.getId(), 0);
            double wear = calculateTrackAnnualWear(track, load, state);
            track.degrade(wear);
            degradedTracks++;
            if (track.getCondition() < CRITICAL_CONDITION_THRESHOLD || track.isDamaged()) {
                criticalTracks++;
            }
        }

        int criticalTrains = 0;
        for (RollingStock train : state.getFleet()) {
            boolean active = isTrainActive(state, train);
            double wear = calculateTrainAnnualWear(train, active, state);
            train.incrementAge();
            train.degrade(wear);
            if (train.getCondition() < CRITICAL_CONDITION_THRESHOLD) {
                criticalTrains++;
            }
        }

        List<String> warnings = new ArrayList<>();
        if (criticalTracks > 0) {
            warnings.add("Uwaga: " + criticalTracks + " odcinków torów wymaga pilnego remontu.");
        }
        if (criticalTrains > 0) {
            warnings.add("Uwaga: " + criticalTrains + " składów ma krytyczny stan techniczny.");
        }

        double networkRisk = calculateNetworkFailureRisk(state);
        return new MaintenanceSummary(degradedTracks, criticalTracks, criticalTrains, networkRisk, warnings);
    }

    public long calculateNetworkPreventiveInspectionCost(GameState state) {
        Objects.requireNonNull(state);
        GameConfig config = state.getConfig();
        double total = 0.0;

        for (TrackSegment track : state.getTracks()) {
            if (track.getCondition() < PREVENTIVE_TARGET_THRESHOLD || track.isDamaged()) {
                double target = Math.min(100.0, track.getCondition() + TRACK_INSPECTION_GAIN);
                total += economyService.calculateTrackRepairCost(track, target, config) * 0.78;
            }
        }
        for (RollingStock train : state.getFleet()) {
            if (train.getCondition() < PREVENTIVE_TARGET_THRESHOLD) {
                double target = Math.min(100.0, train.getCondition() + TRAIN_INSPECTION_GAIN);
                total += economyService.calculateTrainServiceCost(train, target, config) * 0.80;
            }
        }
        return Math.round(total * state.getMaintenanceCostMultiplier());
    }

    public long performNetworkPreventiveInspection(GameState state) {
        Objects.requireNonNull(state);
        long cost = calculateNetworkPreventiveInspectionCost(state);
        if (cost <= 0) {
            throw new IllegalStateException("Sieć i tabor są w bardzo dobrym stanie — przegląd prewencyjny nie jest potrzebny.");
        }

        state.spendForInvestment(cost);
        for (TrackSegment track : state.getTracks()) {
            if (track.getCondition() < PREVENTIVE_TARGET_THRESHOLD || track.isDamaged()) {
                track.repair(TRACK_INSPECTION_GAIN);
            }
        }
        for (RollingStock train : state.getFleet()) {
            if (train.getCondition() < PREVENTIVE_TARGET_THRESHOLD) {
                train.service(TRAIN_INSPECTION_GAIN);
            }
        }
        return cost;
    }

    public long calculatePreventiveTrackOverhaulCost(TrackSegment track, GameState state) {
        Objects.requireNonNull(track);
        Objects.requireNonNull(state);
        long standardRepair = economyService.calculateTrackRepairCost(track, 100.0, state.getConfig());
        return Math.round(standardRepair * 0.85 * state.getMaintenanceCostMultiplier());
    }

    public long performPreventiveTrackOverhaul(GameState state, String trackId) {
        Objects.requireNonNull(state);
        TrackSegment track = state.findTrackById(trackId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono odcinka toru: " + trackId));
        if (track.getCondition() >= 99.0 && !track.isDamaged()) {
            throw new IllegalStateException("Ten odcinek toru ma już pełną sprawność techniczną.");
        }

        long cost = calculatePreventiveTrackOverhaulCost(track, state);
        state.spendForInvestment(cost);
        track.repair(100.0);
        track.setDamaged(false);
        return cost;
    }

    private boolean isTrainActive(GameState state, RollingStock train) {
        if (!train.isAssigned()) {
            return false;
        }
        return state.findRouteById(train.getAssignedRouteId())
                .map(Route::isActive)
                .orElse(false);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }
}
