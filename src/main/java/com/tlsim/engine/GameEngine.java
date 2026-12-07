package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;
import com.tlsim.model.YearReport;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class GameEngine {
    public static final String HIGH_SPEED_TECH_ID = "TECH_HIGH_SPEED";

    private final MapGenerator mapGenerator;
    private final NetworkService networkService;
    private final EconomyService economyService;
    private final MaintenanceService maintenanceService;
    private final IncidentEngine incidentEngine;
    private final MinistryService ministryService;
    private final ResearchService researchService;
    private final TenderService tenderService;

    public GameEngine() {
        this(new MapGenerator(), new NetworkService());
    }

    public GameEngine(MapGenerator mapGenerator, NetworkService networkService) {
        this(mapGenerator, networkService, new EconomyService(networkService));
    }

    public GameEngine(MapGenerator mapGenerator, NetworkService networkService, EconomyService economyService) {
        this(
                mapGenerator,
                networkService,
                economyService,
                new MaintenanceService(networkService, economyService)
        );
    }

    public GameEngine(MapGenerator mapGenerator, NetworkService networkService,
                      EconomyService economyService, MaintenanceService maintenanceService) {
        this(
                mapGenerator,
                networkService,
                economyService,
                maintenanceService,
                new IncidentEngine(networkService, maintenanceService)
        );
    }

    public GameEngine(MapGenerator mapGenerator, NetworkService networkService,
                      EconomyService economyService, MaintenanceService maintenanceService,
                      IncidentEngine incidentEngine) {
        this(
                mapGenerator,
                networkService,
                economyService,
                maintenanceService,
                incidentEngine,
                new MinistryService(networkService),
                new ResearchService(),
                new TenderService(economyService)
        );
    }

    public GameEngine(MapGenerator mapGenerator, NetworkService networkService,
                      EconomyService economyService, MaintenanceService maintenanceService,
                      IncidentEngine incidentEngine, MinistryService ministryService,
                      ResearchService researchService, TenderService tenderService) {
        this.mapGenerator = Objects.requireNonNull(mapGenerator, "Generator mapy jest wymagany.");
        this.networkService = Objects.requireNonNull(networkService, "Serwis sieci jest wymagany.");
        this.economyService = Objects.requireNonNull(economyService, "Serwis ekonomii jest wymagany.");
        this.maintenanceService = Objects.requireNonNull(maintenanceService, "Serwis utrzymania jest wymagany.");
        this.incidentEngine = Objects.requireNonNull(incidentEngine, "Silnik awarii jest wymagany.");
        this.ministryService = Objects.requireNonNull(ministryService, "Serwis ministerstwa jest wymagany.");
        this.researchService = Objects.requireNonNull(researchService, "Serwis badań jest wymagany.");
        this.tenderService = Objects.requireNonNull(tenderService, "Serwis przetargów jest wymagany.");
    }

    public GameState startNewGame(GameConfig config) {
        GameState state = mapGenerator.createInitialGameState(config);
        state.setPhase(GameState.GamePhase.NEW_YEAR);
        state.resetCurrentYearInvestmentSpending();
        researchService.initializeTechnologies(state);
        ministryService.initializeMinistry(state);
        tenderService.generateAnnualTenders(state);
        state.setPhase(GameState.GamePhase.PLANNING);
        return state;
    }

    public YearReport advanceYear(GameState state) {
        beginSimulation(state);
        YearReport report = completeSimulationAndEvaluate(state);
        if (!state.isGameOver()) {
            startNextYear(state);
        }
        return report;
    }

    public void beginSimulation(GameState state) {
        ensurePlanningAllowed(state);
        state.setPhase(GameState.GamePhase.SIMULATION);
    }

    public YearReport completeSimulationAndEvaluate(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        if (state.isGameOver()) {
            throw new IllegalStateException("Rozgrywka została już zakończona.");
        }
        if (state.getPhase() != GameState.GamePhase.SIMULATION) {
            throw new IllegalStateException("Ewaluacja wymaga wcześniejszego rozpoczęcia fazy Symulacji.");
        }

        long investmentSpending = state.getCurrentYearInvestmentSpending();
        long startingBudget = state.getBudget() + investmentSpending;

        IncidentEngine.IncidentBatchResult incidentBatch = incidentEngine.simulateAnnualIncidents(state);
        EconomyService.AnnualEconomyResult economy = economyService.simulateAnnualEconomy(
                state,
                incidentBatch.totalCapacityPenalty()
        );
        MaintenanceService.MaintenanceSummary maintenanceSummary = maintenanceService.applyAnnualWear(state);
        List<String> researchHighlights = researchService.advanceAnnualResearch(state);
        TenderService.TenderResolutionResult tenderResult = tenderService.resolveAnnualTenders(state);

        if (incidentBatch.trustPenalty() > 0) {
            state.adjustMinistryTrust(-incidentBatch.trustPenalty());
        }
        if (tenderResult.trustDelta() != 0) {
            state.adjustMinistryTrust(tenderResult.trustDelta());
        }

        MinistryService.MinistryEvaluationResult ministryResult = ministryService.evaluateYearMinistry(
                state,
                economy.passengersTransported(),
                economy.freightTonsTransported()
        );

        long incidentCosts = incidentBatch.totalFinancialCost();
        int incidentsCount = incidentBatch.incidents().size();
        long totalTransportRevenue = economy.transportRevenue() + tenderResult.budgetAdjustment();
        long totalMinistrySubsidy = economy.ministrySubsidy()
                + ministryResult.bonusBudget()
                - ministryResult.penaltyBudget();

        long netOperating = totalTransportRevenue
                + totalMinistrySubsidy
                - economy.operatingCosts()
                - economy.maintenanceCosts()
                - incidentCosts;
        state.adjustBudget(netOperating);

        state.setPhase(GameState.GamePhase.EVALUATION);

        List<String> highlights = new ArrayList<>();
        highlights.addAll(ministryResult.highlights());
        highlights.addAll(researchHighlights);
        highlights.addAll(tenderResult.highlights());
        highlights.addAll(incidentBatch.highlights());
        highlights.addAll(economy.highlights());
        highlights.addAll(maintenanceSummary.warnings());
        ministryService.evaluateEndConditions(state, highlights);

        YearReport report = new YearReport(
                state.getCurrentYear(),
                startingBudget,
                totalTransportRevenue,
                totalMinistrySubsidy,
                economy.operatingCosts(),
                economy.maintenanceCosts(),
                incidentCosts,
                investmentSpending,
                state.getBudget(),
                economy.passengersTransported(),
                economy.freightTonsTransported(),
                state.getAverageRailShare(),
                state.getAverageTrackCondition(),
                state.getMinistryTrust(),
                incidentsCount,
                highlights
        );
        state.addYearReport(report);
        return report;
    }

    public void startNextYear(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        if (state.getPhase() != GameState.GamePhase.EVALUATION) {
            throw new IllegalStateException("Nowy rok można rozpocząć dopiero po fazie Ewaluacji.");
        }
        if (state.isGameOver()) {
            return;
        }
        state.setPhase(GameState.GamePhase.NEW_YEAR);
        state.setCurrentYear(state.getCurrentYear() + 1);
        state.resetCurrentYearInvestmentSpending();
        ministryService.handleNewYearPolitics(state);
        tenderService.generateAnnualTenders(state);
        state.setPhase(GameState.GamePhase.PLANNING);
    }

    public void startTechnologyResearch(GameState state, String techId) {
        ensurePlanningAllowed(state);
        researchService.startResearch(state, techId);
    }

    public void submitTenderBid(GameState state, String tenderId) {
        ensurePlanningAllowed(state);
        tenderService.submitBid(state, tenderId);
    }

    public void setMaintenanceLevel(GameState state, GameState.MaintenanceLevel level) {
        ensurePlanningAllowed(state);
        state.setMaintenanceLevel(level);
    }

    public long performNetworkPreventiveInspection(GameState state) {
        ensurePlanningAllowed(state);
        long cost = maintenanceService.performNetworkPreventiveInspection(state);
        ministryService.refreshCurrentGoalProgress(state);
        return cost;
    }

    public long performPreventiveTrackOverhaul(GameState state, String trackId) {
        ensurePlanningAllowed(state);
        long cost = maintenanceService.performPreventiveTrackOverhaul(state, trackId);
        ministryService.refreshCurrentGoalProgress(state);
        return cost;
    }

    public TrackSegment buildTrack(GameState state, String fromCityId, String toCityId,
                                   TrackSegment.TrackType type, boolean electrified) {
        ensurePlanningAllowed(state);
        Objects.requireNonNull(type, "Typ linii jest wymagany.");

        City from = state.findCityById(fromCityId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono miasta: " + fromCityId));
        City to = state.findCityById(toCityId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono miasta: " + toCityId));

        if (from.getId().equals(to.getId())) {
            throw new IllegalArgumentException("Nie można połączyć miasta z samym sobą.");
        }
        if (state.findTrackBetween(from.getId(), to.getId()).isPresent()) {
            throw new IllegalStateException("Połączenie kolejowe między tymi miastami już istnieje.");
        }
        if (type == TrackSegment.TrackType.HIGH_SPEED && !state.isTechnologyUnlocked(HIGH_SPEED_TECH_ID)) {
            throw new IllegalStateException("Budowa Kolei Dużych Prędkości wymaga odblokowania technologii " + HIGH_SPEED_TECH_ID + ".");
        }

        boolean effectiveElectrified = electrified || type == TrackSegment.TrackType.HIGH_SPEED;
        double lengthKm = networkService.calculateDistanceKm(from, to);
        long cost = economyService.calculateTrackBuildCost(lengthKm, type, effectiveElectrified, state.getConfig());
        state.spendForInvestment(cost);

        TrackSegment track = new TrackSegment(
                state.nextEntityId("TRK"),
                from.getId(),
                to.getId(),
                lengthKm,
                type,
                effectiveElectrified,
                100.0
        );
        state.addTrack(track);
        ministryService.refreshCurrentGoalProgress(state);
        return track;
    }

    public void upgradeTrack(GameState state, String trackId, TrackSegment.TrackType targetType) {
        ensurePlanningAllowed(state);
        Objects.requireNonNull(targetType, "Docelowy typ toru jest wymagany.");

        TrackSegment track = state.findTrackById(trackId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono odcinka toru: " + trackId));
        if (targetType.ordinal() <= track.getTrackType().ordinal()) {
            throw new IllegalStateException("Wybrany typ toru nie stanowi modernizacji obecnej linii.");
        }
        if (targetType == TrackSegment.TrackType.HIGH_SPEED && !state.isTechnologyUnlocked(HIGH_SPEED_TECH_ID)) {
            throw new IllegalStateException("Modernizacja do KDP wymaga odblokowania technologii " + HIGH_SPEED_TECH_ID + ".");
        }

        long cost = economyService.calculateTrackUpgradeCost(track, targetType, state.getConfig());
        state.spendForInvestment(cost);
        track.upgradeTo(targetType);
        ministryService.refreshCurrentGoalProgress(state);
    }

    public void electrifyTrack(GameState state, String trackId) {
        ensurePlanningAllowed(state);
        TrackSegment track = state.findTrackById(trackId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono odcinka toru: " + trackId));
        if (track.isElectrified()) {
            throw new IllegalStateException("Ten odcinek toru jest już zelektryfikowany.");
        }

        long cost = economyService.calculateTrackElectrificationCost(track, state.getConfig());
        state.spendForInvestment(cost);
        track.electrify();
        ministryService.refreshCurrentGoalProgress(state);
    }

    public void repairTrack(GameState state, String trackId, double targetCondition) {
        ensurePlanningAllowed(state);
        TrackSegment track = state.findTrackById(trackId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono odcinka toru: " + trackId));
        double clampedTarget = Math.max(0.0, Math.min(100.0, targetCondition));
        if (clampedTarget <= track.getCondition() && !track.isDamaged()) {
            throw new IllegalStateException("Odcinek toru nie wymaga naprawy do wskazanego poziomu.");
        }

        long cost = economyService.calculateTrackRepairCost(track, clampedTarget, state.getConfig());
        state.spendForInvestment(cost);
        track.repair(Math.max(0.0, clampedTarget - track.getCondition()));
        if (track.isDamaged() && clampedTarget >= 50.0) {
            track.setDamaged(false);
        }
        ministryService.refreshCurrentGoalProgress(state);
    }

    public void upgradeStation(GameState state, String cityId) {
        ensurePlanningAllowed(state);
        City city = state.findCityById(cityId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono miasta: " + cityId));
        if (!city.canUpgradeStation()) {
            throw new IllegalStateException("Stacja w mieście " + city.getName() + " ma już maksymalny poziom.");
        }

        long cost = economyService.calculateStationUpgradeCost(city, state.getConfig());
        state.spendForInvestment(cost);
        city.upgradeStation();
    }

    public RollingStock buyTrain(GameState state, TrainType type, String customName) {
        ensurePlanningAllowed(state);
        Objects.requireNonNull(type, "Typ taboru jest wymagany.");

        if (type.requiresTechnology() && !state.isTechnologyUnlocked(type.getRequiredTechnologyId())) {
            throw new IllegalStateException("Zakup taboru " + type.getDisplayName()
                    + " wymaga odblokowania technologii " + type.getRequiredTechnologyId() + ".");
        }

        long cost = economyService.calculateTrainPurchaseCost(type, state.getConfig());
        state.spendForInvestment(cost);

        String id = state.nextEntityId("TRN");
        String name = (customName == null || customName.isBlank())
                ? type.getDisplayName() + " #" + id.substring(id.indexOf('_') + 1)
                : customName.trim();

        RollingStock train = new RollingStock(id, name, type, 100.0, 0);
        state.addTrain(train);
        return train;
    }

    public long sellTrain(GameState state, String trainId) {
        ensurePlanningAllowed(state);
        RollingStock train = state.findTrainById(trainId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono składu: " + trainId));

        if (train.isAssigned()) {
            unassignTrain(state, trainId);
        }

        long resaleValue = train.getResaleValue();
        state.removeTrain(trainId);
        state.adjustBudget(resaleValue);
        return resaleValue;
    }

    public void serviceTrain(GameState state, String trainId, double targetCondition) {
        ensurePlanningAllowed(state);
        RollingStock train = state.findTrainById(trainId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono składu: " + trainId));

        double clampedTarget = Math.max(0.0, Math.min(100.0, targetCondition));
        if (clampedTarget <= train.getCondition()) {
            throw new IllegalStateException("Skład ma już stan techniczny wyższy lub równy docelowemu.");
        }

        long cost = economyService.calculateTrainServiceCost(train, clampedTarget, state.getConfig());
        state.spendForInvestment(cost);
        train.service(clampedTarget - train.getCondition());
    }

    public Route createRoute(GameState state, String name, TrainType.ServiceCategory category,
                             List<String> cityIds, double tariffRate) {
        ensurePlanningAllowed(state);
        if (cityIds == null || cityIds.size() < 2) {
            throw new IllegalArgumentException("Połączenie musi zawierać co najmniej dwa miasta.");
        }

        List<String> trackSegmentIds = new ArrayList<>();
        for (int i = 0; i < cityIds.size() - 1; i++) {
            String from = cityIds.get(i);
            String to = cityIds.get(i + 1);
            TrackSegment segment = state.findTrackBetween(from, to)
                    .orElseThrow(() -> new IllegalStateException("Brak odcinka toru między " + from + " a " + to + "."));
            trackSegmentIds.add(segment.getId());
        }

        Route route = new Route(
                state.nextEntityId("RTE"),
                name,
                category,
                cityIds,
                trackSegmentIds,
                tariffRate
        );

        NetworkService.ValidationResult validation = networkService.validateRoute(state, route);
        if (!validation.valid()) {
            throw new IllegalArgumentException(validation.message());
        }

        state.addRoute(route);
        return route;
    }

    public Route createShortestRoute(GameState state, String name, TrainType.ServiceCategory category,
                                     String fromCityId, String toCityId,
                                     boolean requireElectrified, double tariffRate) {
        ensurePlanningAllowed(state);
        NetworkService.PathResult path = networkService.findShortestPath(state, fromCityId, toCityId, requireElectrified)
                .orElseThrow(() -> new IllegalStateException("Nie znaleziono połączenia kolejowego między wybranymi miastami."));

        return createRoute(state, name, category, path.cityIds(), tariffRate);
    }

    public void updateRouteTariff(GameState state, String routeId, double newTariffRate) {
        ensurePlanningAllowed(state);
        Route route = state.findRouteById(routeId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono połączenia: " + routeId));
        route.setTariffRate(newTariffRate);
    }

    public void setRouteActive(GameState state, String routeId, boolean active) {
        ensurePlanningAllowed(state);
        Route route = state.findRouteById(routeId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono połączenia: " + routeId));
        route.setActive(active);
    }

    public void deleteRoute(GameState state, String routeId) {
        ensurePlanningAllowed(state);
        Route route = state.findRouteById(routeId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono połączenia: " + routeId));

        for (String trainId : List.copyOf(route.getAssignedTrainIds())) {
            state.findTrainById(trainId).ifPresent(train -> train.setAssignedRouteId(null));
            route.unassignTrain(trainId);
        }
        state.removeRoute(routeId);
    }

    public void assignTrainToRoute(GameState state, String trainId, String routeId) {
        ensurePlanningAllowed(state);
        RollingStock train = state.findTrainById(trainId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono składu: " + trainId));
        Route route = state.findRouteById(routeId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono połączenia: " + routeId));

        if (train.isAssigned()) {
            throw new IllegalStateException("Skład jest już przypisany do innego połączenia.");
        }

        NetworkService.ValidationResult validation = networkService.validateTrainForRoute(state, route, train.getType());
        if (!validation.valid()) {
            throw new IllegalStateException(validation.message());
        }

        route.assignTrain(train.getId());
        train.setAssignedRouteId(route.getId());
    }

    public void unassignTrain(GameState state, String trainId) {
        ensurePlanningAllowed(state);
        RollingStock train = state.findTrainById(trainId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono składu: " + trainId));

        if (!train.isAssigned()) {
            return;
        }
        state.findRouteById(train.getAssignedRouteId())
                .ifPresent(route -> route.unassignTrain(train.getId()));
        train.setAssignedRouteId(null);
    }

    protected void ensurePlanningAllowed(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        if (state.isGameOver()) {
            throw new IllegalStateException("Rozgrywka została już zakończona.");
        }
        if (state.getPhase() != GameState.GamePhase.PLANNING) {
            throw new IllegalStateException("Operacje planowania są dozwolone wyłącznie w fazie Planowania.");
        }
    }

    public MapGenerator getMapGenerator() {
        return mapGenerator;
    }

    public NetworkService getNetworkService() {
        return networkService;
    }

    public EconomyService getEconomyService() {
        return economyService;
    }

    public MaintenanceService getMaintenanceService() {
        return maintenanceService;
    }

    public IncidentEngine getIncidentEngine() {
        return incidentEngine;
    }

    public MinistryService getMinistryService() {
        return ministryService;
    }

    public ResearchService getResearchService() {
        return researchService;
    }

    public TenderService getTenderService() {
        return tenderService;
    }
}
