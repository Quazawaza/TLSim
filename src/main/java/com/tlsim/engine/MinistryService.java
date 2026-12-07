package com.tlsim.engine;

import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.MinistryGoal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Random;

public class MinistryService {
    private static final int ELECTION_CYCLE_YEARS = 4;

    private final NetworkService networkService;

    public record MinistryEvaluationResult(
            long bonusBudget,
            long penaltyBudget,
            int trustDelta,
            boolean goalCompleted,
            boolean goalFailed,
            List<String> highlights
    ) {
    }

    public MinistryService(NetworkService networkService) {
        this.networkService = Objects.requireNonNull(networkService, "Serwis sieci jest wymagany.");
    }

    public MinistryService() {
        this(new NetworkService());
    }

    public void initializeMinistry(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        state.setNextElectionYear(state.getCurrentYear() + ELECTION_CYCLE_YEARS);
        if (state.getActiveMinistryGoal() == null) {
            state.setActiveMinistryGoal(generateGoalForVision(state, state.getGovernmentVision()));
            refreshCurrentGoalProgress(state);
        }
    }

    public List<String> handleNewYearPolitics(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        List<String> announcements = new ArrayList<>();

        if (state.getConfig().isPoliticalShiftsEnabled() && state.getCurrentYear() >= state.getNextElectionYear()) {
            MinistryGoal.GovernmentVision previous = state.getGovernmentVision();
            MinistryGoal.GovernmentVision next = pickNextVision(state, previous);
            state.setGovernmentVision(next);
            state.setNextElectionYear(state.getCurrentYear() + ELECTION_CYCLE_YEARS);

            if (next != previous) {
                announcements.add("Zmiana rządu! Nowa wizja ministerstwa: " + next.getDisplayName() + ".");
            } else {
                announcements.add("Wybory utrzymują dotychczasowy kierunek polityki: " + next.getDisplayName() + ".");
            }
        }

        if (state.getActiveMinistryGoal() == null || !state.getActiveMinistryGoal().isActive()) {
            if (state.getActiveMinistryGoal() != null) {
                state.archiveActiveGoal();
            }
            MinistryGoal newGoal = generateGoalForVision(state, state.getGovernmentVision());
            state.setActiveMinistryGoal(newGoal);
            refreshCurrentGoalProgress(state);
            announcements.add("Nowy cel ministerstwa: " + newGoal.getTitle() + " (do roku " + newGoal.getDeadlineYear() + ").");
        }

        return Collections.unmodifiableList(announcements);
    }

    public void refreshCurrentGoalProgress(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        MinistryGoal goal = state.getActiveMinistryGoal();
        if (goal == null || !goal.isActive()) {
            return;
        }
        switch (goal.getMetric()) {
            case RAIL_SHARE_PERCENT -> goal.updateProgress(state.getAverageRailShare() * 100.0);
            case ELECTRIFIED_PERCENT -> goal.updateProgress(state.getElectrificationRatio() * 100.0);
            case AVERAGE_TRACK_CONDITION -> goal.updateProgress(state.getAverageTrackCondition());
            case CONNECTED_CITIES -> goal.updateProgress(networkService.countConnectedCities(state));
            case PASSENGERS_TRANSPORTED, FREIGHT_TONS -> {
            }
        }
    }

    public MinistryEvaluationResult evaluateYearMinistry(GameState state, long passengersTransported,
                                                         long freightTonsTransported) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        List<String> highlights = new ArrayList<>();
        long bonusBudget = 0L;
        long penaltyBudget = 0L;
        int trustDelta = 0;
        boolean goalCompleted = false;
        boolean goalFailed = false;

        MinistryGoal goal = state.getActiveMinistryGoal();
        if (goal != null && goal.isActive()) {
            double currentMetric = measureGoalMetric(state, goal.getMetric(), passengersTransported, freightTonsTransported);
            goal.updateProgress(currentMetric);

            if (goal.isCompleted()) {
                goalCompleted = true;
                bonusBudget += goal.getRewardBudget();
                trustDelta += goal.getTrustReward();
                highlights.add("Zrealizowano cel ministerstwa: " + goal.getTitle()
                        + " (premia +" + formatMillions(goal.getRewardBudget()) + ", zaufanie +" + goal.getTrustReward() + ").");
                state.archiveActiveGoal();
            } else {
                goal.evaluateAtYear(state.getCurrentYear());
                if (goal.isFailed()) {
                    goalFailed = true;
                    trustDelta -= goal.getTrustPenalty();
                    penaltyBudget += Math.round(goal.getRewardBudget() * 0.25);
                    highlights.add("Nie zrealizowano celu ministerstwa: " + goal.getTitle()
                            + " (kara -" + formatMillions(penaltyBudget) + ", zaufanie -" + goal.getTrustPenalty() + ").");
                    state.archiveActiveGoal();
                }
            }
        }

        double avgCondition = state.getAverageTrackCondition();
        if (avgCondition < 35.0) {
            trustDelta -= 5;
            highlights.add("Krytyczny stan sieci obniżył zaufanie ministerstwa (-5).");
        } else if (avgCondition >= 78.0) {
            trustDelta += 2;
        }

        if (state.getAverageRailShare() >= 0.45) {
            trustDelta += 2;
        }

        if (trustDelta != 0) {
            state.adjustMinistryTrust(trustDelta);
        }

        return new MinistryEvaluationResult(
                bonusBudget,
                penaltyBudget,
                trustDelta,
                goalCompleted,
                goalFailed,
                Collections.unmodifiableList(highlights)
        );
    }

    public void evaluateEndConditions(GameState state, List<String> highlights) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        Objects.requireNonNull(highlights, "Lista komunikatów jest wymagana.");

        long bankruptcyThreshold = state.getConfig().getDifficulty().getBankruptcyThreshold();
        if (state.getBudget() < bankruptcyThreshold) {
            String reason = "Budżet spadł poniżej progu bankructwa (" + bankruptcyThreshold + " PLN).";
            state.finishGame(GameState.GameStatus.BANKRUPTCY, reason);
            highlights.add("BANKRUCTWO: " + reason);
            return;
        }

        if (state.getMinistryTrust() <= 0) {
            String reason = "Ministerstwo odwołało zarządcę z powodu całkowitej utraty zaufania.";
            state.finishGame(GameState.GameStatus.DISMISSED, reason);
            highlights.add("ZWOLNIENIE: " + reason);
            return;
        }

        GameConfig config = state.getConfig();
        switch (config.getVictoryCondition()) {
            case MODERNIZATION_TERM -> {
                if (state.getCurrentYear() >= config.getTargetEndYear()) {
                    if (state.getMinistryTrust() >= 40) {
                        String reason = "Ukończono kadencję modernizacyjną do roku " + config.getTargetEndYear() + ".";
                        state.finishGame(GameState.GameStatus.VICTORY, reason);
                        highlights.add("SUKCES: " + reason);
                    } else {
                        String reason = "Zakończono kadencję ze zbyt niskim zaufaniem ministerstwa (" + state.getMinistryTrust() + "%).";
                        state.finishGame(GameState.GameStatus.DISMISSED, reason);
                        highlights.add("PORAŻKA: " + reason);
                    }
                }
            }
            case RAIL_DOMINANCE -> {
                if (state.getAverageRailShare() >= config.getTargetRailShare()) {
                    String reason = "Osiągnięto docelowy udział kolei w rynku transportowym ("
                            + Math.round(state.getAverageRailShare() * 100) + "%).";
                    state.finishGame(GameState.GameStatus.VICTORY, reason);
                    highlights.add("SUKCES: " + reason);
                }
            }
            case GREEN_NETWORK -> {
                if (state.getElectrificationRatio() >= 0.75 && state.getAverageTrackCondition() >= 75.0) {
                    String reason = "Zbudowano nowoczesną i zelektryfikowaną sieć kolejową.";
                    state.finishGame(GameState.GameStatus.VICTORY, reason);
                    highlights.add("SUKCES: " + reason);
                }
            }
            case SANDBOX -> {
            }
        }
    }

    public MinistryGoal generateGoalForVision(GameState state, MinistryGoal.GovernmentVision vision) {
        int currentYear = state.getCurrentYear();
        int deadline = currentYear + 2;
        double subsidyMult = state.getConfig().getDifficulty().getSubsidyMultiplier();
        int connectedCities = networkService.countConnectedCities(state);
        int totalCities = state.getCities().size();
        double electrifiedPct = state.getElectrificationRatio() * 100.0;
        double railSharePct = state.getAverageRailShare() * 100.0;
        double avgCondition = state.getAverageTrackCondition();

        return switch (vision) {
            case PASSENGER_MOBILITY -> {
                if (connectedCities < totalCities && (state.getArchivedGoals().size() % 2 == 0)) {
                    int targetCities = Math.min(totalCities, connectedCities + 1);
                    yield new MinistryGoal(
                            state.nextEntityId("GOAL"),
                            "Walka z wykluczeniem komunikacyjnym",
                            "Włącz do sieci kolejowej co najmniej " + targetCities + " miast do końca " + deadline + " r.",
                            MinistryGoal.GoalMetric.CONNECTED_CITIES,
                            targetCities,
                            deadline,
                            Math.round(2_200_000 * subsidyMult),
                            12,
                            14
                    );
                }
                double targetPassengers = Math.max(40_000, estimatePassengerTarget(state));
                yield new MinistryGoal(
                        state.nextEntityId("GOAL"),
                        "Program rozwoju przewozów pasażerskich",
                        "Przewieź co najmniej " + Math.round(targetPassengers) + " pasażerów w jednym roku.",
                        MinistryGoal.GoalMetric.PASSENGERS_TRANSPORTED,
                        targetPassengers,
                        deadline,
                        Math.round(2_400_000 * subsidyMult),
                        12,
                        15
                );
            }
            case INDUSTRIAL_GROWTH -> {
                double targetFreight = Math.max(25_000, estimateFreightTarget(state));
                yield new MinistryGoal(
                        state.nextEntityId("GOAL"),
                        "Korytarz surowcowy i przemysłowy",
                        "Przewieź co najmniej " + Math.round(targetFreight) + " ton towarów w jednym roku.",
                        MinistryGoal.GoalMetric.FREIGHT_TONS,
                        targetFreight,
                        deadline,
                        Math.round(2_600_000 * subsidyMult),
                        12,
                        14
                );
            }
            case GREEN_TRANSITION -> {
                if (electrifiedPct < 90.0) {
                    double targetElectrified = Math.min(100.0, Math.round(electrifiedPct + 15.0));
                    yield new MinistryGoal(
                            state.nextEntityId("GOAL"),
                            "Program elektryfikacji sieci",
                            "Osiągnij co najmniej " + Math.round(targetElectrified) + "% zelektryfikowanych odcinków.",
                            MinistryGoal.GoalMetric.ELECTRIFIED_PERCENT,
                            targetElectrified,
                            deadline,
                            Math.round(2_500_000 * subsidyMult),
                            14,
                            14
                    );
                }
                double targetShare = Math.min(80.0, Math.round(railSharePct + 6.0));
                yield new MinistryGoal(
                        state.nextEntityId("GOAL"),
                        "Przeniesienie ruchu z dróg na tory",
                        "Podnieś średni udział kolei w transporcie do " + Math.round(targetShare) + "%.",
                        MinistryGoal.GoalMetric.RAIL_SHARE_PERCENT,
                        targetShare,
                        deadline,
                        Math.round(2_500_000 * subsidyMult),
                        14,
                        14
                );
            }
            case FISCAL_AUSTERITY -> {
                double targetCondition = Math.min(88.0, Math.max(65.0, Math.round(avgCondition + 10.0)));
                yield new MinistryGoal(
                        state.nextEntityId("GOAL"),
                        "Standard niezawodności infrastruktury",
                        "Utrzymaj średni stan techniczny torów na poziomie min. " + Math.round(targetCondition) + "%.",
                        MinistryGoal.GoalMetric.AVERAGE_TRACK_CONDITION,
                        targetCondition,
                        deadline,
                        Math.round(1_800_000 * subsidyMult),
                        10,
                        16
                );
            }
        };
    }

    private double measureGoalMetric(GameState state, MinistryGoal.GoalMetric metric,
                                     long passengersTransported, long freightTonsTransported) {
        return switch (metric) {
            case PASSENGERS_TRANSPORTED -> passengersTransported;
            case FREIGHT_TONS -> freightTonsTransported;
            case RAIL_SHARE_PERCENT -> state.getAverageRailShare() * 100.0;
            case ELECTRIFIED_PERCENT -> state.getElectrificationRatio() * 100.0;
            case AVERAGE_TRACK_CONDITION -> state.getAverageTrackCondition();
            case CONNECTED_CITIES -> networkService.countConnectedCities(state);
        };
    }

    private double estimatePassengerTarget(GameState state) {
        long lastPassengers = state.getYearReports().isEmpty()
                ? 42_000L
                : state.getYearReports().get(state.getYearReports().size() - 1).getPassengersTransported();
        return Math.round(Math.max(42_000L, lastPassengers * 1.18) / 1000.0) * 1000.0;
    }

    private double estimateFreightTarget(GameState state) {
        long lastFreight = state.getYearReports().isEmpty()
                ? 28_000L
                : state.getYearReports().get(state.getYearReports().size() - 1).getFreightTonsTransported();
        return Math.round(Math.max(28_000L, lastFreight * 1.20) / 1000.0) * 1000.0;
    }

    private MinistryGoal.GovernmentVision pickNextVision(GameState state, MinistryGoal.GovernmentVision current) {
        MinistryGoal.GovernmentVision[] values = MinistryGoal.GovernmentVision.values();
        Random random = new Random(state.getConfig().getRandomSeed() ^ (state.getCurrentYear() * 7_919L));
        List<MinistryGoal.GovernmentVision> candidates = new ArrayList<>();
        for (MinistryGoal.GovernmentVision v : values) {
            if (v != current) {
                candidates.add(v);
            }
        }
        return candidates.get(random.nextInt(candidates.size()));
    }

    private String formatMillions(long amount) {
        return String.format("%.2f mln PLN", amount / 1_000_000.0);
    }
}
