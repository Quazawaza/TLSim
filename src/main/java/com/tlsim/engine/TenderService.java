package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Tender;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Random;

public class TenderService {
    private static final int MAX_OPEN_TENDERS = 4;
    private static final double LOST_BID_REFUND_RATIO = 0.85;

    private final EconomyService economyService;

    public record TenderResolutionResult(
            int wonCount,
            int lostCount,
            int expiredCount,
            long budgetAdjustment,
            int trustDelta,
            List<String> highlights
    ) {
    }

    public TenderService(EconomyService economyService) {
        this.economyService = Objects.requireNonNull(economyService, "Serwis ekonomii jest wymagany.");
    }

    public TenderService() {
        this(new EconomyService());
    }

    public List<Tender> generateAnnualTenders(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        long seed = state.getConfig().getRandomSeed() ^ (state.getCurrentYear() * 19_391L);
        return generateAnnualTenders(state, new Random(seed));
    }

    public List<Tender> generateAnnualTenders(GameState state, Random random) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        Objects.requireNonNull(random, "Generator losowy jest wymagany.");

        long openCount = state.getTenders().stream().filter(Tender::isOpen).count();
        if (openCount >= MAX_OPEN_TENDERS) {
            return List.of();
        }

        List<Tender> created = new ArrayList<>();
        int slots = (int) Math.min(3, MAX_OPEN_TENDERS - openCount);

        if (slots > 0 && !hasOpenTenderOfType(state, Tender.TenderType.ROLLING_STOCK_DISCOUNT)) {
            Tender trainTender = createRollingStockTender(state, random);
            state.addTender(trainTender);
            created.add(trainTender);
            slots--;
        }

        if (slots > 0 && !hasOpenTenderOfType(state, Tender.TenderType.TRACK_MODERNIZATION)) {
            Tender trackTender = createTrackModernizationTender(state, random);
            if (trackTender != null) {
                state.addTender(trackTender);
                created.add(trackTender);
                slots--;
            }
        }

        if (slots > 0 && !hasOpenTenderOfType(state, Tender.TenderType.PUBLIC_SERVICE_CONTRACT)) {
            Tender contractTender = createPublicServiceContractTender(state, random);
            state.addTender(contractTender);
            created.add(contractTender);
        }

        return Collections.unmodifiableList(created);
    }

    public void submitBid(GameState state, String tenderId) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        Tender tender = state.getTenders().stream()
                .filter(t -> t.getId().equals(tenderId))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono przetargu: " + tenderId));

        if (!tender.isOpen()) {
            throw new IllegalStateException("Ten przetarg został już rozstrzygnięty lub wygasł.");
        }
        if (tender.isBidSubmitted()) {
            throw new IllegalStateException("Oferta w tym przetargu została już złożona.");
        }
        if (tender.getExpirationYear() < state.getCurrentYear()) {
            tender.markExpired();
            throw new IllegalStateException("Termin składania ofert w tym przetargu już minął.");
        }
        if (tender.getType() == Tender.TenderType.ROLLING_STOCK_DISCOUNT
                && tender.getOfferedTrainType() != null
                && tender.getOfferedTrainType().requiresTechnology()
                && !state.isTechnologyUnlocked(tender.getOfferedTrainType().getRequiredTechnologyId())) {
            throw new IllegalStateException("Brak wymaganej technologii dla taboru z przetargu.");
        }

        state.spendForInvestment(tender.getBidCost());
        tender.submitBid();
    }

    public TenderResolutionResult resolveAnnualTenders(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        long seed = state.getConfig().getRandomSeed() ^ (state.getCurrentYear() * 53_173L);
        return resolveAnnualTenders(state, new Random(seed));
    }

    public TenderResolutionResult resolveAnnualTenders(GameState state, Random random) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        Objects.requireNonNull(random, "Generator losowy jest wymagany.");

        int wonCount = 0;
        int lostCount = 0;
        int expiredCount = 0;
        long budgetAdjustment = 0L;
        int trustDelta = 0;
        List<String> highlights = new ArrayList<>();

        for (Tender tender : state.getTenders()) {
            if (!tender.isOpen()) {
                continue;
            }
            if (tender.isBidSubmitted()) {
                double trustBonus = (state.getMinistryTrust() - 50) * 0.003;
                double winChance = Math.max(0.10, Math.min(0.98, tender.getSuccessProbability() + trustBonus));
                if (random.nextDouble() < winChance) {
                    tender.markWon();
                    wonCount++;
                    long payout = applyWonTender(state, tender);
                    budgetAdjustment += payout;
                    if (tender.getType() == Tender.TenderType.PUBLIC_SERVICE_CONTRACT) {
                        trustDelta += 4;
                    } else {
                        trustDelta += 2;
                    }
                    highlights.add("Wygrany przetarg: " + tender.getTitle() + ".");
                } else {
                    tender.markLost();
                    lostCount++;
                    long refund = Math.round(tender.getBidCost() * LOST_BID_REFUND_RATIO);
                    budgetAdjustment += refund;
                    highlights.add("Przegrany przetarg: " + tender.getTitle() + " (zwrot wadium).");
                }
            } else if (tender.getExpirationYear() <= state.getCurrentYear()) {
                tender.markExpired();
                expiredCount++;
            }
        }

        return new TenderResolutionResult(
                wonCount,
                lostCount,
                expiredCount,
                budgetAdjustment,
                trustDelta,
                Collections.unmodifiableList(highlights)
        );
    }

    private long applyWonTender(GameState state, Tender tender) {
        return switch (tender.getType()) {
            case ROLLING_STOCK_DISCOUNT -> {
                TrainType type = tender.getOfferedTrainType() != null
                        ? tender.getOfferedTrainType()
                        : TrainType.ELECTRIC_REGIONAL;
                String id = state.nextEntityId("TRN");
                RollingStock train = new RollingStock(
                        id,
                        type.getDisplayName() + " (Przetarg)",
                        type,
                        100.0,
                        0
                );
                state.addTrain(train);
                yield 0L;
            }
            case TRACK_MODERNIZATION -> {
                if (tender.getTargetTrackId() != null) {
                    state.findTrackById(tender.getTargetTrackId()).ifPresent(track -> {
                        if (!track.isElectrified()) {
                            track.electrify();
                        } else if (track.getTrackType() == TrackSegment.TrackType.SINGLE_TRACK) {
                            track.upgradeTo(TrackSegment.TrackType.DOUBLE_TRACK);
                        }
                        track.repair(100.0);
                        track.setDamaged(false);
                    });
                }
                yield 0L;
            }
            case PUBLIC_SERVICE_CONTRACT -> tender.getRewardValue();
        };
    }

    private Tender createRollingStockTender(GameState state, Random random) {
        List<TrainType> unlockedTypes = new ArrayList<>();
        for (TrainType type : TrainType.values()) {
            if (!type.requiresTechnology() || state.isTechnologyUnlocked(type.getRequiredTechnologyId())) {
                unlockedTypes.add(type);
            }
        }
        TrainType chosen = unlockedTypes.get(random.nextInt(unlockedTypes.size()));
        long regularCost = economyService.calculateTrainPurchaseCost(chosen, state.getConfig());
        long discountedCost = Math.round(regularCost * 0.74);
        long savings = Math.max(0L, regularCost - discountedCost);

        return new Tender(
                state.nextEntityId("TND"),
                "Przetarg na tabor: " + chosen.getDisplayName(),
                "Zakup nowego składu " + chosen.getDisplayName() + " z rabatem ok. 26% względem ceny katalogowej.",
                Tender.TenderType.ROLLING_STOCK_DISCOUNT,
                discountedCost,
                savings,
                0.72,
                state.getCurrentYear() + 1,
                chosen,
                null
        );
    }

    private Tender createTrackModernizationTender(GameState state, Random random) {
        TrackSegment target = state.getTracks().stream()
                .filter(t -> !t.isElectrified() || t.getCondition() < 75.0 || t.getTrackType() == TrackSegment.TrackType.SINGLE_TRACK)
                .min(Comparator.comparingDouble(TrackSegment::getCondition))
                .orElse(null);

        if (target == null) {
            return null;
        }

        String label = formatTrackLabel(state, target);
        long standardEstimate = economyService.calculateTrackRepairCost(target, 100.0, state.getConfig())
                + (!target.isElectrified()
                ? economyService.calculateTrackElectrificationCost(target, state.getConfig())
                : economyService.calculateTrackUpgradeCost(target, TrackSegment.TrackType.DOUBLE_TRACK, state.getConfig()));
        long bidCost = Math.max(450_000L, Math.round(standardEstimate * 0.68));
        long savings = Math.max(200_000L, standardEstimate - bidCost);

        String actionDesc = !target.isElectrified()
                ? "Kompleksowy remont i elektryfikacja linii " + label + " ze wsparciem funduszy publicznych."
                : "Modernizacja i przywrócenie pełnej sprawności linii " + label + " w preferencyjnej cenie.";

        return new Tender(
                state.nextEntityId("TND"),
                "Modernizacja odcinka: " + label,
                actionDesc,
                Tender.TenderType.TRACK_MODERNIZATION,
                bidCost,
                savings,
                0.70 + random.nextDouble() * 0.12,
                state.getCurrentYear() + 1,
                null,
                target.getId()
        );
    }

    private Tender createPublicServiceContractTender(GameState state, Random random) {
        double subsidyMult = state.getConfig().getDifficulty().getSubsidyMultiplier();
        long bidFee = Math.round((420_000L + random.nextInt(180_000)) * state.getConfig().getDifficulty().getCostMultiplier());
        long payout = Math.round((1_650_000L + random.nextInt(700_000)) * subsidyMult);

        return new Tender(
                state.nextEntityId("TND"),
                "Regionalny kontrakt przewozowy",
                "Udział w przetargu samorządowym na obsługę przewozów — wysoka dotacja i wzrost zaufania po wygranej.",
                Tender.TenderType.PUBLIC_SERVICE_CONTRACT,
                bidFee,
                payout,
                0.68 + random.nextDouble() * 0.14,
                state.getCurrentYear() + 1,
                null,
                null
        );
    }

    private boolean hasOpenTenderOfType(GameState state, Tender.TenderType type) {
        return state.getTenders().stream().anyMatch(t -> t.isOpen() && t.getType() == type);
    }

    private String formatTrackLabel(GameState state, TrackSegment track) {
        String from = state.findCityById(track.getFromCityId()).map(City::getName).orElse(track.getFromCityId());
        String to = state.findCityById(track.getToCityId()).map(City::getName).orElse(track.getToCityId());
        return from + " - " + to;
    }
}
