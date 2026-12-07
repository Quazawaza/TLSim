package com.tlsim.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class YearReport {
    private int year;
    private long startingBudget;
    private long transportRevenue;
    private long ministrySubsidy;
    private long operatingCosts;
    private long maintenanceCosts;
    private long incidentCosts;
    private long investmentSpending;
    private long endingBudget;
    private long passengersTransported;
    private long freightTonsTransported;
    private double averageRailShare;
    private double averageTrackCondition;
    private int ministryTrust;
    private int incidentsCount;
    private List<String> highlights;

    public YearReport(int year, long startingBudget, long transportRevenue, long ministrySubsidy,
                      long operatingCosts, long maintenanceCosts, long incidentCosts,
                      long investmentSpending, long endingBudget, long passengersTransported,
                      long freightTonsTransported, double averageRailShare,
                      double averageTrackCondition, int ministryTrust, int incidentsCount,
                      List<String> highlights) {
        this.year = year;
        this.startingBudget = startingBudget;
        this.transportRevenue = transportRevenue;
        this.ministrySubsidy = ministrySubsidy;
        this.operatingCosts = operatingCosts;
        this.maintenanceCosts = maintenanceCosts;
        this.incidentCosts = incidentCosts;
        this.investmentSpending = investmentSpending;
        this.endingBudget = endingBudget;
        this.passengersTransported = passengersTransported;
        this.freightTonsTransported = freightTonsTransported;
        this.averageRailShare = averageRailShare;
        this.averageTrackCondition = averageTrackCondition;
        this.ministryTrust = ministryTrust;
        this.incidentsCount = incidentsCount;
        this.highlights = highlights == null ? new ArrayList<>() : new ArrayList<>(highlights);
    }

    public long getTotalRevenue() {
        return transportRevenue + ministrySubsidy;
    }

    public long getTotalOperatingExpenses() {
        return operatingCosts + maintenanceCosts + incidentCosts;
    }

    public long getNetOperatingResult() {
        return getTotalRevenue() - getTotalOperatingExpenses();
    }

    public int getYear() {
        return year;
    }

    public long getStartingBudget() {
        return startingBudget;
    }

    public long getTransportRevenue() {
        return transportRevenue;
    }

    public long getMinistrySubsidy() {
        return ministrySubsidy;
    }

    public long getOperatingCosts() {
        return operatingCosts;
    }

    public long getMaintenanceCosts() {
        return maintenanceCosts;
    }

    public long getIncidentCosts() {
        return incidentCosts;
    }

    public long getInvestmentSpending() {
        return investmentSpending;
    }

    public long getEndingBudget() {
        return endingBudget;
    }

    public long getPassengersTransported() {
        return passengersTransported;
    }

    public long getFreightTonsTransported() {
        return freightTonsTransported;
    }

    public double getAverageRailShare() {
        return averageRailShare;
    }

    public double getAverageTrackCondition() {
        return averageTrackCondition;
    }

    public int getMinistryTrust() {
        return ministryTrust;
    }

    public int getIncidentsCount() {
        return incidentsCount;
    }

    public List<String> getHighlights() {
        return Collections.unmodifiableList(highlights);
    }
}
