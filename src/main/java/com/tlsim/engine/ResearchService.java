package com.tlsim.engine;

import com.tlsim.model.GameState;
import com.tlsim.model.Technology;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class ResearchService {
    public static final String TECH_DIAGNOSTICS = "TECH_DIAGNOSTICS";
    public static final String TECH_MODERN_SIGNALING = "TECH_MODERN_SIGNALING";
    public static final String TECH_EFFICIENT_TRACTION = "TECH_EFFICIENT_TRACTION";
    public static final String TECH_HEAVY_FREIGHT = "TECH_HEAVY_FREIGHT";
    public static final String TECH_INTERCITY = "TECH_INTERCITY";
    public static final String TECH_SMART_TICKETING = "TECH_SMART_TICKETING";
    public static final String TECH_HIGH_SPEED = "TECH_HIGH_SPEED";

    public void initializeTechnologies(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        if (!state.getTechnologies().isEmpty()) {
            return;
        }

        state.addTechnology(new Technology(
                TECH_DIAGNOSTICS,
                "Diagnostyka predykcyjna torowisk",
                "Czujniki i pojazdy pomiarowe obniżają koszty utrzymania (-12%) oraz ryzyko awarii (-12%).",
                Technology.Category.MAINTENANCE,
                1_800_000,
                1,
                null,
                0.88,
                0.88,
                1.00
        ));
        state.addTechnology(new Technology(
                TECH_MODERN_SIGNALING,
                "Nowoczesna sygnalizacja ETCS",
                "Cyfrowe sterowanie ruchem znacząco ogranicza ryzyko awarii (-24%) i poprawia punktualność (+4% przychodu).",
                Technology.Category.AUTOMATION,
                2_400_000,
                2,
                null,
                0.96,
                0.76,
                1.04
        ));
        state.addTechnology(new Technology(
                TECH_EFFICIENT_TRACTION,
                "Efektywna trakcja i rekuperacja",
                "Nowoczesne podstacje trakcyjne zmniejszają koszty utrzymania (-10%) i zwiększają rentowność (+6%).",
                Technology.Category.INFRASTRUCTURE,
                2_200_000,
                1,
                null,
                0.90,
                0.95,
                1.06
        ));
        state.addTechnology(new Technology(
                TECH_HEAVY_FREIGHT,
                "Ciężka trakcja towarowa",
                "Odblokowuje elektryczne lokomotywy ciężkie oraz podnosi efektywność przewozów (+5%).",
                Technology.Category.ROLLING_STOCK,
                2_600_000,
                1,
                TECH_EFFICIENT_TRACTION,
                0.97,
                0.95,
                1.05
        ));
        state.addTechnology(new Technology(
                TECH_INTERCITY,
                "Technologia taboru InterCity",
                "Odblokowuje szybkie składy Ekspres InterCity oraz zwiększa wpływy biletowe (+8%).",
                Technology.Category.ROLLING_STOCK,
                3_000_000,
                2,
                TECH_EFFICIENT_TRACTION,
                1.00,
                0.95,
                1.08
        ));
        state.addTechnology(new Technology(
                TECH_SMART_TICKETING,
                "Zintegrowany system biletowy",
                "Cyfrowa sprzedaż i dynamiczne taryfy zwiększają przychody z przewozów (+10%).",
                Technology.Category.AUTOMATION,
                2_100_000,
                1,
                TECH_MODERN_SIGNALING,
                1.00,
                1.00,
                1.10
        ));
        state.addTechnology(new Technology(
                TECH_HIGH_SPEED,
                "Kolej Dużych Prędkości (KDP)",
                "Odblokowuje linie KDP i składy 250 km/h oraz podnosi konkurencyjność całej sieci (+12%).",
                Technology.Category.INFRASTRUCTURE,
                5_000_000,
                3,
                TECH_INTERCITY,
                0.98,
                0.92,
                1.12
        ));
    }

    public long calculateResearchCost(Technology technology, GameState state) {
        Objects.requireNonNull(technology, "Technologia jest wymagana.");
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        return Math.round(technology.getResearchCost() * state.getConfig().getDifficulty().getCostMultiplier());
    }

    public Optional<Technology> getActiveResearch(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        return state.getTechnologies().stream()
                .filter(Technology::isInProgress)
                .findFirst();
    }

    public boolean canStartResearch(GameState state, String techId) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        if (getActiveResearch(state).isPresent()) {
            return false;
        }
        Optional<Technology> techOpt = state.findTechnologyById(techId);
        if (techOpt.isEmpty()) {
            return false;
        }
        Technology tech = techOpt.get();
        if (tech.isUnlocked() || tech.isInProgress()) {
            return false;
        }
        if (tech.hasPrerequisite() && !state.isTechnologyUnlocked(tech.getPrerequisiteId())) {
            return false;
        }
        return state.getBudget() >= calculateResearchCost(tech, state);
    }

    public void startResearch(GameState state, String techId) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        Technology tech = state.findTechnologyById(techId)
                .orElseThrow(() -> new IllegalArgumentException("Nie znaleziono technologii: " + techId));

        if (tech.isUnlocked()) {
            throw new IllegalStateException("Technologia " + tech.getName() + " jest już odblokowana.");
        }
        if (tech.isInProgress()) {
            throw new IllegalStateException("Badania nad technologią " + tech.getName() + " już trwają.");
        }
        Optional<Technology> active = getActiveResearch(state);
        if (active.isPresent()) {
            throw new IllegalStateException("Aktualnie trwają już badania nad: " + active.get().getName() + ".");
        }
        if (tech.hasPrerequisite() && !state.isTechnologyUnlocked(tech.getPrerequisiteId())) {
            String prereqName = state.findTechnologyById(tech.getPrerequisiteId())
                    .map(Technology::getName)
                    .orElse(tech.getPrerequisiteId());
            throw new IllegalStateException("Wymagana wcześniejsza technologia: " + prereqName + ".");
        }

        long cost = calculateResearchCost(tech, state);
        state.spendForInvestment(cost);
        tech.startResearch();
    }

    public List<String> advanceAnnualResearch(GameState state) {
        Objects.requireNonNull(state, "Stan gry jest wymagany.");
        List<String> highlights = new ArrayList<>();
        for (Technology tech : state.getTechnologies()) {
            if (!tech.isInProgress()) {
                continue;
            }
            boolean completed = tech.advanceResearchYear();
            if (completed) {
                highlights.add("Ukończono badania R&D! Odblokowano: " + tech.getName() + ".");
            } else {
                highlights.add("Postęp badań nad „" + tech.getName() + "” — pozostało lat: " + tech.getRemainingYears() + ".");
            }
        }
        return Collections.unmodifiableList(highlights);
    }
}
