package com.tlsim.model;

import java.util.Objects;

public class Tender {
    public enum TenderType {
        ROLLING_STOCK_DISCOUNT("Dostawa taboru"),
        TRACK_MODERNIZATION("Modernizacja linii"),
        PUBLIC_SERVICE_CONTRACT("Kontrakt przewozowy");

        private final String displayName;

        TenderType(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    public enum TenderStatus {
        OPEN("Otwarty"),
        WON("Wygrany"),
        LOST("Przegrany"),
        EXPIRED("Wygasły");

        private final String displayName;

        TenderStatus(String displayName) {
            this.displayName = displayName;
        }

        public String getDisplayName() {
            return displayName;
        }
    }

    private String id;
    private String title;
    private String description;
    private TenderType type;
    private long bidCost;
    private long rewardValue;
    private double successProbability;
    private int expirationYear;
    private TrainType offeredTrainType;
    private String targetTrackId;
    private TenderStatus status;
    private boolean bidSubmitted;

    public Tender(String id, String title, String description, TenderType type,
                  long bidCost, long rewardValue, double successProbability,
                  int expirationYear, TrainType offeredTrainType, String targetTrackId) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identyfikator przetargu nie może być pusty.");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("Tytuł przetargu nie może być pusty.");
        }
        if (bidCost < 0 || rewardValue < 0) {
            throw new IllegalArgumentException("Kwoty przetargu nie mogą być ujemne.");
        }
        this.id = id;
        this.title = title;
        this.description = description == null ? "" : description;
        this.type = Objects.requireNonNull(type, "Typ przetargu jest wymagany.");
        this.bidCost = bidCost;
        this.rewardValue = rewardValue;
        this.successProbability = Math.max(0.05, Math.min(1.0, successProbability));
        this.expirationYear = expirationYear;
        this.offeredTrainType = offeredTrainType;
        this.targetTrackId = targetTrackId;
        this.status = TenderStatus.OPEN;
        this.bidSubmitted = false;
    }

    public boolean isOpen() {
        return status == TenderStatus.OPEN;
    }

    public boolean isBidSubmitted() {
        return bidSubmitted;
    }

    public void submitBid() {
        if (!isOpen()) {
            throw new IllegalStateException("Przetarg nie jest już otwarty.");
        }
        if (bidSubmitted) {
            throw new IllegalStateException("Oferta w tym przetargu została już złożona.");
        }
        this.bidSubmitted = true;
    }

    public void markWon() {
        this.status = TenderStatus.WON;
    }

    public void markLost() {
        this.status = TenderStatus.LOST;
    }

    public void markExpired() {
        if (status == TenderStatus.OPEN) {
            this.status = TenderStatus.EXPIRED;
        }
    }

    public String getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public String getDescription() {
        return description;
    }

    public TenderType getType() {
        return type;
    }

    public long getBidCost() {
        return bidCost;
    }

    public long getRewardValue() {
        return rewardValue;
    }

    public double getSuccessProbability() {
        return successProbability;
    }

    public int getExpirationYear() {
        return expirationYear;
    }

    public TrainType getOfferedTrainType() {
        return offeredTrainType;
    }

    public String getTargetTrackId() {
        return targetTrackId;
    }

    public TenderStatus getStatus() {
        return status;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Tender tender)) {
            return false;
        }
        return Objects.equals(id, tender.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
