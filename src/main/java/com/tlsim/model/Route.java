package com.tlsim.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class Route {
    private String id;
    private String name;
    private TrainType.ServiceCategory category;
    private List<String> cityIds;
    private List<String> trackSegmentIds;
    private List<String> assignedTrainIds;
    private double tariffRate;
    private boolean active;

    public Route(String id, String name, TrainType.ServiceCategory category,
                 List<String> cityIds, List<String> trackSegmentIds, double tariffRate) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Identyfikator połączenia nie może być pusty.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Nazwa połączenia nie może być pusta.");
        }
        if (cityIds == null || cityIds.size() < 2) {
            throw new IllegalArgumentException("Połączenie musi obejmować co najmniej dwa miasta.");
        }
        if (trackSegmentIds == null || trackSegmentIds.size() != cityIds.size() - 1) {
            throw new IllegalArgumentException("Liczba odcinków toru musi odpowiadać liczbie połączeń między miastami.");
        }
        if (tariffRate <= 0) {
            throw new IllegalArgumentException("Stawka taryfowa musi być dodatnia.");
        }
        this.id = id;
        this.name = name;
        this.category = Objects.requireNonNull(category, "Kategoria przewozu jest wymagana.");
        this.cityIds = new ArrayList<>(cityIds);
        this.trackSegmentIds = new ArrayList<>(trackSegmentIds);
        this.assignedTrainIds = new ArrayList<>();
        this.tariffRate = tariffRate;
        this.active = true;
    }

    public boolean assignTrain(String trainId) {
        if (trainId == null || trainId.isBlank() || assignedTrainIds.contains(trainId)) {
            return false;
        }
        return assignedTrainIds.add(trainId);
    }

    public boolean unassignTrain(String trainId) {
        return assignedTrainIds.remove(trainId);
    }

    public String getOriginCityId() {
        return cityIds.get(0);
    }

    public String getDestinationCityId() {
        return cityIds.get(cityIds.size() - 1);
    }

    public int getStopCount() {
        return cityIds.size();
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Nazwa połączenia nie może być pusta.");
        }
        this.name = name;
    }

    public TrainType.ServiceCategory getCategory() {
        return category;
    }

    public List<String> getCityIds() {
        return Collections.unmodifiableList(cityIds);
    }

    public List<String> getTrackSegmentIds() {
        return Collections.unmodifiableList(trackSegmentIds);
    }

    public List<String> getAssignedTrainIds() {
        return Collections.unmodifiableList(assignedTrainIds);
    }

    public double getTariffRate() {
        return tariffRate;
    }

    public void setTariffRate(double tariffRate) {
        if (tariffRate <= 0) {
            throw new IllegalArgumentException("Stawka taryfowa musi być dodatnia.");
        }
        this.tariffRate = tariffRate;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Route route)) {
            return false;
        }
        return Objects.equals(id, route.id);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id);
    }
}
