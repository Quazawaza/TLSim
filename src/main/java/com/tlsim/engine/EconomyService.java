package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public class EconomyService {
    private static final double ELECTRIFICATION_COST_PER_KM = 18_000.0;
    private static final double REPAIR_COST_PER_KM_PER_POINT = 250.0;
    private static final double TRAIN_SERVICE_COST_RATIO = 0.0035;
    private static final long BASE_MINISTRY_SUBSIDY = 2_400_000L;
    private static final double PASSENGER_REFERENCE_TARIFF = 28.0;
    private static final double FREIGHT_REFERENCE_TARIFF = 42.0;

    private final NetworkService networkService;

    public record AnnualEconomyResult(
            long transportRevenue,
            long ministrySubsidy,
            long operatingCosts,
            long maintenanceCosts,
            long passengersTransported,
            long freightTonsTransported,
            List<String> highlights
    ) {
    }

    public EconomyService(NetworkService networkService) {
        this.networkService = Objects.requireNonNull(networkService, "Serwis sieci jest wymagany.");
    }

    public EconomyService() {
        this(new NetworkService());
    }

    public long calculateTrackBuildCost(double lengthKm, TrackSegment.TrackType type,
                                        boolean electrified, GameConfig config) {
        double base = lengthKm * type.getBuildCostPerKm();
        if (electrified && type != TrackSegment.TrackType.HIGH_SPEED) {
            base += lengthKm * ELECTRIFICATION_COST_PER_KM;
        }
        return Math.round(base * config.getDifficulty().getCostMultiplier());
    }

    public long calculateTrackUpgradeCost(TrackSegment track, TrackSegment.TrackType targetType, GameConfig config) {
        double deltaPerKm = Math.max(20_000.0, targetType.getBuildCostPerKm() - track.getTrackType().getBuildCostPerKm() * 0.6);
        double total = track.getLengthKm() * deltaPerKm;
        if (targetType == TrackSegment.TrackType.HIGH_SPEED && !track.isElectrified()) {
            total += track.getLengthKm() * ELECTRIFICATION_COST_PER_KM;
        }
        return Math.round(total * config.getDifficulty().getCostMultiplier());
    }

    public long calculateTrackElectrificationCost(TrackSegment track, GameConfig config) {
        return Math.round(track.getLengthKm() * ELECTRIFICATION_COST_PER_KM * config.getDifficulty().getCostMultiplier());
    }

    public long calculateTrackRepairCost(TrackSegment track, double targetCondition, GameConfig config) {
        double delta = Math.max(0.0, Math.min(100.0, targetCondition) - track.getCondition());
        double typeMultiplier = switch (track.getTrackType()) {
            case SINGLE_TRACK -> 1.0;
            case DOUBLE_TRACK -> 1.45;
            case HIGH_SPEED -> 2.1;
        };
        double damageExtra = track.isDamaged() ? track.getLengthKm() * 8_000.0 : 0.0;
        double raw = track.getLengthKm() * delta * REPAIR_COST_PER_KM_PER_POINT * typeMultiplier + damageExtra;
        return Math.round(raw * config.getDifficulty().getCostMultiplier());
    }

    public long calculateStationUpgradeCost(City city, GameConfig config) {
        long base = city.getStationLevel() == 1 ? 1_800_000L : 3_600_000L;
        return Math.round(base * config.getDifficulty().getCostMultiplier());
    }

    public long calculateTrainPurchaseCost(TrainType type, GameConfig config) {
        return Math.round(type.getPurchaseCost() * config.getDifficulty().getCostMultiplier());
    }

    public long calculateTrainServiceCost(RollingStock train, double targetCondition, GameConfig config) {
        double delta = Math.max(0.0, Math.min(100.0, targetCondition) - train.getCondition());
        double raw = train.getType().getPurchaseCost() * TRAIN_SERVICE_COST_RATIO * delta;
        return Math.round(raw * config.getDifficulty().getCostMultiplier());
    }

    public long calculateAnnualTrackMaintenance(GameState state) {
        double costMultiplier = state.getConfig().getDifficulty().getCostMultiplier()
                * state.getMaintenanceCostMultiplier()
                * state.getMaintenanceLevel().getCostMultiplier();
        double total = 0.0;
        for (TrackSegment track : state.getTracks()) {
            total += track.getAnnualMaintenanceCost() * costMultiplier;
        }
        return Math.round(total);
    }

    public long calculateAnnualFleetOperatingCost(GameState state) {
        double costMultiplier = state.getConfig().getDifficulty().getCostMultiplier();
        double total = 0.0;
        for (RollingStock train : state.getFleet()) {
            double activityFactor = isTrainRunning(state, train) ? 1.0 : 0.30;
            total += train.getType().getAnnualOperatingCost() * activityFactor * costMultiplier;
        }
        return Math.round(total);
    }

    public long calculateAnnualMinistrySubsidy(GameState state) {
        double trustFactor = 0.55 + (state.getMinistryTrust() / 100.0) * 0.75;
        double difficultyFactor = state.getConfig().getDifficulty().getSubsidyMultiplier();
        double visionFactor = state.getGovernmentVision().getSubsidyMultiplier();
        return Math.round(BASE_MINISTRY_SUBSIDY * trustFactor * difficultyFactor * visionFactor);
    }

    public AnnualEconomyResult simulateAnnualEconomy(GameState state, double globalCapacityPenalty) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        double clampedPenalty = Math.max(0.0, Math.min(0.60, globalCapacityPenalty));
        double globalAvailability = 1.0 - clampedPenalty;

        long totalRevenue = 0L;
        long totalPassengers = 0L;
        long totalFreightTons = 0L;

        Map<String, Double> cityServiceScore = new HashMap<>();
        for (City city : state.getCities()) {
            cityServiceScore.put(city.getId(), 0.0);
        }

        double techRevenueMultiplier = state.getRevenueMultiplier();
        double passengerVisionBonus = state.getGovernmentVision().getPassengerBonusMultiplier();
        double freightVisionBonus = state.getGovernmentVision().getFreightBonusMultiplier();

        for (Route route : state.getRoutes()) {
            if (!route.isActive() || route.getAssignedTrainIds().isEmpty()) {
                continue;
            }
            if (!networkService.validateRoute(state, route).valid()) {
                continue;
            }

            double routeEfficiency = networkService.getRouteCapacityEfficiency(state, route) * globalAvailability;
            double routeDemand = calculateRouteAnnualDemand(state, route);
            double tariffFactor = calculateTariffDemandFactor(route);
            double effectiveDemand = routeDemand * tariffFactor;

            double routeSupplyCapacity = 0.0;
            double routeQualityBonus = 0.0;
            int validTrainCount = 0;

            for (String trainId : route.getAssignedTrainIds()) {
                RollingStock train = state.findTrainById(trainId).orElse(null);
                if (train == null) {
                    continue;
                }
                if (!networkService.validateTrainForRoute(state, route, train.getType()).valid()) {
                    continue;
                }
                double travelHours = networkService.estimateTravelTimeHours(state, route, train.getType());
                double dailyTrips = Math.max(1.0, Math.min(8.0, 14.0 / Math.max(1.0, travelHours)));
                double annualTrainCapacity = train.getType().getCapacity() * dailyTrips * 36.0
                        * train.getEffectiveReliability() * routeEfficiency;
                routeSupplyCapacity += annualTrainCapacity;
                routeQualityBonus += (train.getType().isElectric() ? 0.14 : 0.07)
                        * (train.getCondition() / 100.0);
                validTrainCount++;
            }

            if (validTrainCount == 0) {
                continue;
            }

            double volume = Math.min(effectiveDemand, routeSupplyCapacity);
            double visionBonus = route.getCategory() == TrainType.ServiceCategory.PASSENGER
                    ? passengerVisionBonus
                    : freightVisionBonus;

            long routeRevenue = Math.round(volume * route.getTariffRate() * techRevenueMultiplier * visionBonus);
            totalRevenue += routeRevenue;

            if (route.getCategory() == TrainType.ServiceCategory.PASSENGER) {
                totalPassengers += Math.round(volume);
            } else {
                totalFreightTons += Math.round(volume);
            }

            double perCityContribution = (0.35 * validTrainCount + routeQualityBonus) * routeEfficiency * tariffFactor;
            for (String cityId : route.getCityIds()) {
                cityServiceScore.merge(cityId, perCityContribution, Double::sum);
            }
        }

        List<String> highlights = updateRoadCompetitionAndCityGrowth(state, cityServiceScore);
        long subsidy = calculateAnnualMinistrySubsidy(state);
        long operatingCosts = calculateAnnualFleetOperatingCost(state);
        long maintenanceCosts = calculateAnnualTrackMaintenance(state);

        return new AnnualEconomyResult(
                totalRevenue,
                subsidy,
                operatingCosts,
                maintenanceCosts,
                totalPassengers,
                totalFreightTons,
                highlights
        );
    }

    private double calculateRouteAnnualDemand(GameState state, Route route) {
        double demandSum = 0.0;
        for (String cityId : route.getCityIds()) {
            City city = state.findCityById(cityId).orElse(null);
            if (city == null) {
                continue;
            }
            double railAttractiveness = 0.45 + city.getRailShare();
            if (route.getCategory() == TrainType.ServiceCategory.PASSENGER) {
                demandSum += city.getPassengerDemand() * 6.5 * railAttractiveness;
            } else {
                demandSum += city.getFreightDemand() * 5.5 * railAttractiveness;
            }
        }
        double routeLengthKm = Math.max(40.0, networkService.calculateRouteLengthKm(state, route));
        double lengthFactor = Math.min(1.6, 0.75 + routeLengthKm / 300.0);
        return demandSum * lengthFactor;
    }

    private double calculateTariffDemandFactor(Route route) {
        double reference = route.getCategory() == TrainType.ServiceCategory.PASSENGER
                ? PASSENGER_REFERENCE_TARIFF
                : FREIGHT_REFERENCE_TARIFF;
        double ratio = route.getTariffRate() / reference;
        if (ratio <= 0.7) {
            return 1.25;
        }
        if (ratio <= 1.0) {
            return 1.0 + (1.0 - ratio) * 0.83;
        }
        return Math.max(0.08, Math.pow(1.0 / ratio, 1.8));
    }

    private List<String> updateRoadCompetitionAndCityGrowth(GameState state, Map<String, Double> cityServiceScore) {
        List<String> highlights = new ArrayList<>();
        int growingCities = 0;

        for (City city : state.getCities()) {
            double score = cityServiceScore.getOrDefault(city.getId(), 0.0);
            List<TrackSegment> connectedTracks = networkService.getConnectedTracks(state, city.getId());

            if (connectedTracks.isEmpty() || score < 0.15) {
                city.adjustRoadShare(0.025);
                int mildPopGrowth = (int) Math.round(city.getPopulation() * 0.002);
                city.applyGrowth(mildPopGrowth, 0);
                continue;
            }

            double avgTrackCondition = connectedTracks.stream()
                    .mapToDouble(TrackSegment::getCondition)
                    .average()
                    .orElse(50.0);
            double conditionFactor = (avgTrackCondition - 45.0) / 100.0;
            double railGain = Math.min(0.06, score * 0.025 + Math.max(-0.02, conditionFactor * 0.04));

            city.adjustRoadShare(-railGain);

            double popGrowthRate = 0.005 + city.getRailShare() * 0.022 + (city.getStationLevel() - 1) * 0.004;
            int populationDelta = (int) Math.round(city.getPopulation() * popGrowthRate);
            int industryDelta = (score >= 0.6 && avgTrackCondition >= 55.0) ? 2 : (score >= 0.3 ? 1 : 0);
            city.applyGrowth(populationDelta, industryDelta);
            if (populationDelta > 0) {
                growingCities++;
            }
        }

        if (growingCities > 0) {
            highlights.add("Rozwój transportu szynowego pobudził wzrost w " + growingCities + " miastach.");
        }
        return highlights;
    }

    private boolean isTrainRunning(GameState state, RollingStock train) {
        if (!train.isAssigned()) {
            return false;
        }
        return state.findRouteById(train.getAssignedRouteId())
                .map(Route::isActive)
                .orElse(false);
    }
}
