package com.tlsim.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class GameState {
    public enum GamePhase {
        NEW_YEAR("Nowy Rok"),
        PLANNING("Planowanie"),
        SIMULATION("Symulacja"),
        EVALUATION("Ewaluacja");

        private final String displayName;

        GamePhase(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public enum GameStatus {
        RUNNING("W trakcie"),
        VICTORY("Zwycięstwo"),
        BANKRUPTCY("Bankructwo"),
        DISMISSED("Zwolnienie przez ministerstwo");

        private final String displayName;

        GameStatus(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public enum MaintenanceLevel {
        MINIMAL("Oszczędnościowy", 0.70, 1.35, 1.30),
        STANDARD("Standardowy", 1.00, 1.00, 1.00),
        PREVENTIVE("Prewencyjny", 1.35, 0.62, 0.65);

        private final String displayName;
        private final double costMultiplier;
        private final double wearMultiplier;
        private final double riskMultiplier;

        MaintenanceLevel(String displayName, double costMultiplier, double wearMultiplier, double riskMultiplier) {
            this.displayName = displayName;
            this.costMultiplier = costMultiplier;
            this.wearMultiplier = wearMultiplier;
            this.riskMultiplier = riskMultiplier;
        }

        public String getDisplayName() {
            return displayName;
        }

        public double getCostMultiplier() {
            return costMultiplier;
        }

        public double getWearMultiplier() {
            return wearMultiplier;
        }

        public double getRiskMultiplier() {
            return riskMultiplier;
        }
    }

    private GameConfig config;
    private int currentYear;
    private GamePhase phase;
    private GameStatus status;
    private String endGameReason;

    private long budget;
    private long currentYearInvestmentSpending;
    private int ministryTrust;
    private MinistryGoal.GovernmentVision governmentVision;
    private MaintenanceLevel maintenanceLevel;
    private int nextElectionYear;

    private List<City> cities;
    private List<TrackSegment> tracks;
    private List<RollingStock> fleet;
    private List<Route> routes;
    private MinistryGoal activeMinistryGoal;
    private List<MinistryGoal> archivedGoals;
    private List<Technology> technologies;
    private List<Tender> tenders;
    private List<Incident> incidents;
    private List<YearReport> yearReports;

    private int nextIdSequence;

    public GameState(GameConfig config) {
        this.config = Objects.requireNonNull(config, "Konfiguracja gry jest wymagana.");
        this.currentYear = config.getStartYear();
        this.phase = GamePhase.PLANNING;
        this.status = GameStatus.RUNNING;
        this.endGameReason = "";
        this.budget = config.getDifficulty().getStartingBudget();
        this.currentYearInvestmentSpending = 0L;
        this.ministryTrust = 65;
        this.governmentVision = MinistryGoal.GovernmentVision.PASSENGER_MOBILITY;
        this.maintenanceLevel = MaintenanceLevel.STANDARD;
        this.nextElectionYear = config.getStartYear() + 4;
        this.cities = new ArrayList<>();
        this.tracks = new ArrayList<>();
        this.fleet = new ArrayList<>();
        this.routes = new ArrayList<>();
        this.archivedGoals = new ArrayList<>();
        this.technologies = new ArrayList<>();
        this.tenders = new ArrayList<>();
        this.incidents = new ArrayList<>();
        this.yearReports = new ArrayList<>();
        this.nextIdSequence = 1;
    }

    public String nextEntityId(String prefix) {
        String safePrefix = (prefix == null || prefix.isBlank()) ? "ID" : prefix.trim().toUpperCase();
        return safePrefix + "_" + (nextIdSequence++);
    }

    public void adjustBudget(long delta) {
        this.budget += delta;
    }

    public void spendForInvestment(long cost) {
        if (cost < 0) {
            throw new IllegalArgumentException("Koszt inwestycji nie może być ujemny.");
        }
        if (budget < cost) {
            throw new IllegalStateException("Niewystarczający budżet na realizację inwestycji.");
        }
        this.budget -= cost;
        this.currentYearInvestmentSpending += cost;
    }

    public void resetCurrentYearInvestmentSpending() {
        this.currentYearInvestmentSpending = 0L;
    }

    public void adjustMinistryTrust(int delta) {
        this.ministryTrust = Math.max(0, Math.min(100, this.ministryTrust + delta));
    }

    public void finishGame(GameStatus endStatus, String reason) {
        Objects.requireNonNull(endStatus, "Status końca gry jest wymagany.");
        if (endStatus == GameStatus.RUNNING) {
            throw new IllegalArgumentException("Status końca gry nie może być równy RUNNING.");
        }
        this.status = endStatus;
        this.endGameReason = reason == null ? "" : reason;
    }

    public boolean isGameOver() {
        return status != GameStatus.RUNNING;
    }

    public Optional<City> findCityById(String cityId) {
        return cities.stream().filter(c -> c.getId().equals(cityId)).findFirst();
    }

    public Optional<TrackSegment> findTrackById(String trackId) {
        return tracks.stream().filter(t -> t.getId().equals(trackId)).findFirst();
    }

    public Optional<TrackSegment> findTrackBetween(String cityA, String cityB) {
        return tracks.stream().filter(t -> t.connects(cityA, cityB)).findFirst();
    }

    public Optional<RollingStock> findTrainById(String trainId) {
        return fleet.stream().filter(t -> t.getId().equals(trainId)).findFirst();
    }

    public Optional<Route> findRouteById(String routeId) {
        return routes.stream().filter(r -> r.getId().equals(routeId)).findFirst();
    }

    public Optional<Technology> findTechnologyById(String techId) {
        return technologies.stream().filter(t -> t.getId().equals(techId)).findFirst();
    }

    public boolean isTechnologyUnlocked(String techId) {
        if (techId == null || techId.isBlank()) {
            return true;
        }
        return findTechnologyById(techId).map(Technology::isUnlocked).orElse(false);
    }

    public double getAverageTrackCondition() {
        if (tracks.isEmpty()) {
            return 0.0;
        }
        return tracks.stream().mapToDouble(TrackSegment::getCondition).average().orElse(0.0);
    }

    public double getAverageRailShare() {
        if (cities.isEmpty()) {
            return 0.0;
        }
        return cities.stream().mapToDouble(City::getRailShare).average().orElse(0.0);
    }

    public double getElectrificationRatio() {
        if (tracks.isEmpty()) {
            return 0.0;
        }
        long electrifiedCount = tracks.stream().filter(TrackSegment::isElectrified).count();
        return (double) electrifiedCount / tracks.size();
    }

    public double getMaintenanceCostMultiplier() {
        return technologies.stream()
                .filter(Technology::isUnlocked)
                .mapToDouble(Technology::getMaintenanceCostMultiplier)
                .reduce(1.0, (a, b) -> a * b);
    }

    public double getFailureRiskMultiplier() {
        return technologies.stream()
                .filter(Technology::isUnlocked)
                .mapToDouble(Technology::getFailureRiskMultiplier)
                .reduce(1.0, (a, b) -> a * b);
    }

    public double getRevenueMultiplier() {
        return technologies.stream()
                .filter(Technology::isUnlocked)
                .mapToDouble(Technology::getRevenueMultiplier)
                .reduce(1.0, (a, b) -> a * b);
    }

    public void addCity(City city) {
        cities.add(Objects.requireNonNull(city));
    }

    public void addTrack(TrackSegment track) {
        tracks.add(Objects.requireNonNull(track));
    }

    public void addTrain(RollingStock train) {
        fleet.add(Objects.requireNonNull(train));
    }

    public boolean removeTrain(String trainId) {
        return fleet.removeIf(t -> t.getId().equals(trainId));
    }

    public void addRoute(Route route) {
        routes.add(Objects.requireNonNull(route));
    }

    public boolean removeRoute(String routeId) {
        return routes.removeIf(r -> r.getId().equals(routeId));
    }

    public void addTechnology(Technology technology) {
        Objects.requireNonNull(technology);
        technologies.removeIf(existing -> existing.getId().equals(technology.getId()));
        technologies.add(technology);
    }

    public void addTender(Tender tender) {
        tenders.add(Objects.requireNonNull(tender));
    }

    public void addIncident(Incident incident) {
        incidents.add(Objects.requireNonNull(incident));
    }

    public void addYearReport(YearReport report) {
        yearReports.add(Objects.requireNonNull(report));
    }

    public void archiveActiveGoal() {
        if (activeMinistryGoal != null) {
            archivedGoals.add(activeMinistryGoal);
            activeMinistryGoal = null;
        }
    }

    public GameConfig getConfig() {
        return config;
    }

    public int getCurrentYear() {
        return currentYear;
    }

    public void setCurrentYear(int currentYear) {
        this.currentYear = currentYear;
    }

    public GamePhase getPhase() {
        return phase;
    }

    public void setPhase(GamePhase phase) {
        this.phase = Objects.requireNonNull(phase);
    }

    public GameStatus getStatus() {
        return status;
    }

    public String getEndGameReason() {
        return endGameReason;
    }

    public long getBudget() {
        return budget;
    }

    public long getCurrentYearInvestmentSpending() {
        return currentYearInvestmentSpending;
    }

    public int getMinistryTrust() {
        return ministryTrust;
    }

    public MinistryGoal.GovernmentVision getGovernmentVision() {
        return governmentVision;
    }

    public void setGovernmentVision(MinistryGoal.GovernmentVision governmentVision) {
        this.governmentVision = Objects.requireNonNull(governmentVision);
    }

    public MaintenanceLevel getMaintenanceLevel() {
        return maintenanceLevel == null ? MaintenanceLevel.STANDARD : maintenanceLevel;
    }

    public void setMaintenanceLevel(MaintenanceLevel maintenanceLevel) {
        this.maintenanceLevel = Objects.requireNonNull(maintenanceLevel, "Poziom utrzymania jest wymagany.");
    }

    public int getNextElectionYear() {
        return nextElectionYear;
    }

    public void setNextElectionYear(int nextElectionYear) {
        this.nextElectionYear = nextElectionYear;
    }

    public List<City> getCities() {
        return Collections.unmodifiableList(cities);
    }

    public List<TrackSegment> getTracks() {
        return Collections.unmodifiableList(tracks);
    }

    public List<RollingStock> getFleet() {
        return Collections.unmodifiableList(fleet);
    }

    public List<Route> getRoutes() {
        return Collections.unmodifiableList(routes);
    }

    public MinistryGoal getActiveMinistryGoal() {
        return activeMinistryGoal;
    }

    public void setActiveMinistryGoal(MinistryGoal activeMinistryGoal) {
        this.activeMinistryGoal = activeMinistryGoal;
    }

    public List<MinistryGoal> getArchivedGoals() {
        return Collections.unmodifiableList(archivedGoals);
    }

    public List<Technology> getTechnologies() {
        return Collections.unmodifiableList(technologies);
    }

    public List<Tender> getTenders() {
        return Collections.unmodifiableList(tenders);
    }

    public List<Incident> getIncidents() {
        return Collections.unmodifiableList(incidents);
    }

    public List<YearReport> getYearReports() {
        return Collections.unmodifiableList(yearReports);
    }
}
