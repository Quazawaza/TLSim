package com.tlsim.model;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InstitutionsAndEventsModelTest {

    @Test
    void ministryGoalShouldTrackProgressCompletionAndDeadlineFailure() {
        MinistryGoal goal = new MinistryGoal(
                "G1",
                "Więcej pasażerów",
                "Przewieź 50 000 pasażerów w rok.",
                MinistryGoal.GoalMetric.PASSENGERS_TRANSPORTED,
                50_000,
                1998,
                2_000_000,
                12,
                15
        );

        goal.updateProgress(25_000);
        assertEquals(0.5, goal.getProgressRatio(), 0.0001);
        assertTrue(goal.isActive());

        goal.updateProgress(55_000);
        assertEquals(1.0, goal.getProgressRatio(), 0.0001);
        assertTrue(goal.isCompleted());
        assertFalse(goal.isFailed());

        MinistryGoal missedGoal = new MinistryGoal(
                "G2",
                "Elektryfikacja",
                "Zelektryfikuj 60% sieci.",
                MinistryGoal.GoalMetric.ELECTRIFIED_PERCENT,
                60.0,
                1997,
                1_500_000,
                10,
                12
        );
        missedGoal.updateProgress(30.0);
        missedGoal.evaluateAtYear(1997);
        assertTrue(missedGoal.isFailed());
        assertFalse(missedGoal.isActive());
    }

    @Test
    void technologyAndTenderShouldTransitionStateProperly() {
        Technology tech = new Technology(
                "TECH_ETCS",
                "Cyfrowe sterowanie ruchem",
                "Zmniejsza ryzyko awarii na liniach.",
                Technology.Category.AUTOMATION,
                3_000_000,
                null,
                0.95,
                0.75,
                1.05
        );
        assertFalse(tech.isUnlocked());
        assertFalse(tech.hasPrerequisite());
        tech.unlock();
        assertTrue(tech.isUnlocked());

        Tender tender = new Tender(
                "TN1",
                "Dostawa składu regionalnego",
                "Tańszy zakup taboru w przetargu publicznym.",
                Tender.TenderType.ROLLING_STOCK_DISCOUNT,
                1_300_000,
                500_000,
                0.80,
                1997,
                TrainType.ELECTRIC_REGIONAL,
                null
        );
        assertTrue(tender.isOpen());
        tender.markWon();
        assertEquals(Tender.TenderStatus.WON, tender.getStatus());
        tender.markExpired();
        assertEquals(Tender.TenderStatus.WON, tender.getStatus());
    }

    @Test
    void incidentAndYearReportShouldComputeAggregatesCorrectly() {
        Incident incident = new Incident(
                "INC1",
                1996,
                Incident.IncidentType.TRACK_FAILURE,
                Incident.Severity.HIGH,
                "Pęknięcie szyny",
                "Ograniczenie przepustowości na linii głównej.",
                "T1",
                450_000,
                0.35,
                false
        );
        assertEquals(450_000, incident.getFinancialCost());
        assertThrows(IllegalArgumentException.class, () ->
                new Incident("INC2", 1996, Incident.IncidentType.SIGNALING_FAULT,
                        Incident.Severity.LOW, "Błąd", "", null, -100, 0.1, false));

        YearReport report = new YearReport(
                1996,
                16_000_000,
                4_500_000,
                2_000_000,
                1_800_000,
                900_000,
                450_000,
                3_000_000,
                16_350_000,
                82_000,
                14_500,
                0.38,
                72.5,
                70,
                1,
                List.of("Zrealizowano cel ministerstwa.")
        );

        assertEquals(6_500_000, report.getTotalRevenue());
        assertEquals(3_150_000, report.getTotalOperatingExpenses());
        assertEquals(3_350_000, report.getNetOperatingResult());
        assertEquals(1, report.getHighlights().size());
    }
}
