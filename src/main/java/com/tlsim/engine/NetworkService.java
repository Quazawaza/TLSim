package com.tlsim.engine;

import com.tlsim.model.City;
import com.tlsim.model.GameState;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;
import com.tlsim.model.TrainType;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.PriorityQueue;
import java.util.Set;

public class NetworkService {
    private static final double MAP_SCALE_KM = 680.0;
    private static final double BOTTLENECK_UTILIZATION_THRESHOLD = 0.85;

    public record PathResult(
            List<String> cityIds,
            List<String> trackSegmentIds,
            double totalLengthKm,
            boolean fullyElectrified,
            int bottleneckCapacity,
            String bottleneckTrackId
    ) {
    }

    public record ValidationResult(boolean valid, String message) {
        public static ValidationResult ok() {
            return new ValidationResult(true, "");
        }

        public static ValidationResult error(String message) {
            return new ValidationResult(false, message);
        }
    }

    public record TrackUtilization(
            String trackId,
            int usedCapacity,
            int effectiveCapacity,
            double utilizationRatio,
            boolean overloaded
    ) {
    }

    private record NodeDistance(String cityId, double distanceKm) {
    }

    public double calculateDistanceKm(City from, City to) {
        Objects.requireNonNull(from, "Miasto początkowe jest wymagane.");
        Objects.requireNonNull(to, "Miasto docelowe jest wymagane.");
        double dx = from.getX() - to.getX();
        double dy = from.getY() - to.getY();
        return Math.max(35.0, Math.round(Math.hypot(dx, dy) * MAP_SCALE_KM));
    }

    public List<TrackSegment> getConnectedTracks(GameState state, String cityId) {
        Objects.requireNonNull(state);
        if (cityId == null || cityId.isBlank()) {
            return List.of();
        }
        return state.getTracks().stream()
                .filter(track -> track.involvesCity(cityId))
                .toList();
    }

    public List<String> getNeighborCityIds(GameState state, String cityId) {
        return getConnectedTracks(state, cityId).stream()
                .map(track -> track.getOtherCityId(cityId))
                .distinct()
                .toList();
    }

    public int countConnectedCities(GameState state) {
        Objects.requireNonNull(state);
        Set<String> connected = new HashSet<>();
        for (TrackSegment track : state.getTracks()) {
            connected.add(track.getFromCityId());
            connected.add(track.getToCityId());
        }
        return connected.size();
    }

    public Optional<PathResult> findShortestPath(GameState state, String fromCityId,
                                                 String toCityId, boolean requireElectrified) {
        Objects.requireNonNull(state);
        if (fromCityId == null || toCityId == null || fromCityId.equals(toCityId)) {
            return Optional.empty();
        }
        if (state.findCityById(fromCityId).isEmpty() || state.findCityById(toCityId).isEmpty()) {
            return Optional.empty();
        }

        Map<String, List<TrackSegment>> adjacency = buildAdjacencyMap(state, requireElectrified);
        Map<String, Double> distances = new HashMap<>();
        Map<String, String> previousCity = new HashMap<>();
        Map<String, TrackSegment> previousTrack = new HashMap<>();
        PriorityQueue<NodeDistance> queue = new PriorityQueue<>(Comparator.comparingDouble(NodeDistance::distanceKm));

        distances.put(fromCityId, 0.0);
        queue.add(new NodeDistance(fromCityId, 0.0));

        while (!queue.isEmpty()) {
            NodeDistance current = queue.poll();
            if (current.distanceKm() > distances.getOrDefault(current.cityId(), Double.POSITIVE_INFINITY)) {
                continue;
            }
            if (current.cityId().equals(toCityId)) {
                break;
            }

            for (TrackSegment track : adjacency.getOrDefault(current.cityId(), List.of())) {
                String neighbor = track.getOtherCityId(current.cityId());
                double candidateDist = current.distanceKm() + track.getLengthKm();
                if (candidateDist < distances.getOrDefault(neighbor, Double.POSITIVE_INFINITY)) {
                    distances.put(neighbor, candidateDist);
                    previousCity.put(neighbor, current.cityId());
                    previousTrack.put(neighbor, track);
                    queue.add(new NodeDistance(neighbor, candidateDist));
                }
            }
        }

        if (!previousCity.containsKey(toCityId)) {
            return Optional.empty();
        }

        LinkedList<String> cityPath = new LinkedList<>();
        LinkedList<String> trackPath = new LinkedList<>();
        boolean fullyElectrified = true;
        int minCapacity = Integer.MAX_VALUE;
        String bottleneckTrackId = null;

        String cursor = toCityId;
        cityPath.addFirst(cursor);
        while (!cursor.equals(fromCityId)) {
            TrackSegment track = previousTrack.get(cursor);
            trackPath.addFirst(track.getId());
            if (!track.isElectrified()) {
                fullyElectrified = false;
            }
            int cap = track.getEffectiveCapacity();
            if (cap < minCapacity) {
                minCapacity = cap;
                bottleneckTrackId = track.getId();
            }
            cursor = previousCity.get(cursor);
            cityPath.addFirst(cursor);
        }

        return Optional.of(new PathResult(
                Collections.unmodifiableList(cityPath),
                Collections.unmodifiableList(trackPath),
                distances.get(toCityId),
                fullyElectrified,
                minCapacity,
                bottleneckTrackId
        ));
    }

    public ValidationResult validateRoute(GameState state, Route route) {
        Objects.requireNonNull(state);
        if (route == null) {
            return ValidationResult.error("Trasa nie może być pusta.");
        }

        List<String> cities = route.getCityIds();
        List<String> tracks = route.getTrackSegmentIds();
        if (cities.size() < 2 || tracks.size() != cities.size() - 1) {
            return ValidationResult.error("Nieprawidłowa struktura przystanków i odcinków toru.");
        }

        Set<String> visitedCities = new HashSet<>();
        for (String cityId : cities) {
            if (state.findCityById(cityId).isEmpty()) {
                return ValidationResult.error("Nieznane miasto na trasie: " + cityId);
            }
            if (!visitedCities.add(cityId)) {
                return ValidationResult.error("Trasa nie może zawierać pętli przez to samo miasto.");
            }
        }

        for (int i = 0; i < tracks.size(); i++) {
            String trackId = tracks.get(i);
            Optional<TrackSegment> trackOpt = state.findTrackById(trackId);
            if (trackOpt.isEmpty()) {
                return ValidationResult.error("Nieznany odcinek toru na trasie: " + trackId);
            }
            TrackSegment track = trackOpt.get();
            if (!track.connects(cities.get(i), cities.get(i + 1))) {
                return ValidationResult.error("Odcinek toru " + trackId + " nie łączy kolejnych miast trasy.");
            }
        }

        return ValidationResult.ok();
    }

    public ValidationResult validateTrainForRoute(GameState state, Route route, TrainType trainType) {
        ValidationResult routeValidation = validateRoute(state, route);
        if (!routeValidation.valid()) {
            return routeValidation;
        }
        if (trainType == null) {
            return ValidationResult.error("Typ taboru jest wymagany.");
        }
        if (trainType.getCategory() != route.getCategory()) {
            return ValidationResult.error("Kategoria taboru (" + trainType.getCategory().getDisplayName()
                    + ") nie pasuje do kategorii połączenia (" + route.getCategory().getDisplayName() + ").");
        }
        if (trainType.isElectric()) {
            for (String trackId : route.getTrackSegmentIds()) {
                TrackSegment track = state.findTrackById(trackId).orElseThrow();
                if (!track.isElectrified()) {
                    return ValidationResult.error("Tabor elektryczny wymaga pełnej elektryfikacji trasy (brak trakcji na odcinku "
                            + trackId + ").");
                }
            }
        }
        return ValidationResult.ok();
    }

    public Map<String, Integer> calculateTrackLoads(GameState state) {
        Objects.requireNonNull(state);
        Map<String, Integer> loads = new HashMap<>();
        for (TrackSegment track : state.getTracks()) {
            loads.put(track.getId(), 0);
        }
        for (Route route : state.getRoutes()) {
            if (!route.isActive() || route.getAssignedTrainIds().isEmpty()) {
                continue;
            }
            int trainsOnRoute = route.getAssignedTrainIds().size();
            for (String trackId : route.getTrackSegmentIds()) {
                loads.merge(trackId, trainsOnRoute, Integer::sum);
            }
        }
        return loads;
    }

    public List<TrackUtilization> analyzeTrackUtilizations(GameState state) {
        Map<String, Integer> loads = calculateTrackLoads(state);
        List<TrackUtilization> utilizations = new ArrayList<>();
        for (TrackSegment track : state.getTracks()) {
            int used = loads.getOrDefault(track.getId(), 0);
            int effective = track.getEffectiveCapacity();
            double ratio = (double) used / effective;
            utilizations.add(new TrackUtilization(
                    track.getId(),
                    used,
                    effective,
                    ratio,
                    used > effective
            ));
        }
        utilizations.sort(Comparator.comparingDouble(TrackUtilization::utilizationRatio).reversed());
        return utilizations;
    }

    public List<TrackUtilization> findBottlenecks(GameState state) {
        return analyzeTrackUtilizations(state).stream()
                .filter(u -> u.overloaded() || u.utilizationRatio() >= BOTTLENECK_UTILIZATION_THRESHOLD)
                .toList();
    }

    public double getRouteCapacityEfficiency(GameState state, Route route) {
        Objects.requireNonNull(state);
        Objects.requireNonNull(route);
        Map<String, Integer> loads = calculateTrackLoads(state);
        double efficiency = 1.0;

        for (String trackId : route.getTrackSegmentIds()) {
            Optional<TrackSegment> trackOpt = state.findTrackById(trackId);
            if (trackOpt.isEmpty()) {
                return 0.0;
            }
            TrackSegment track = trackOpt.get();
            int effective = track.getEffectiveCapacity();
            int used = loads.getOrDefault(trackId, 0);
            if (used > effective) {
                efficiency = Math.min(efficiency, (double) effective / used);
            }
            if (track.isDamaged()) {
                efficiency *= 0.75;
            }
        }
        return Math.max(0.15, Math.min(1.0, efficiency));
    }

    public double calculateRouteLengthKm(GameState state, Route route) {
        Objects.requireNonNull(state);
        Objects.requireNonNull(route);
        double total = 0.0;
        for (String trackId : route.getTrackSegmentIds()) {
            total += state.findTrackById(trackId).map(TrackSegment::getLengthKm).orElse(0.0);
        }
        return total;
    }

    public double estimateTravelTimeHours(GameState state, Route route, TrainType trainType) {
        Objects.requireNonNull(state);
        Objects.requireNonNull(route);
        Objects.requireNonNull(trainType);

        double hours = 0.0;
        for (String trackId : route.getTrackSegmentIds()) {
            TrackSegment track = state.findTrackById(trackId)
                    .orElseThrow(() -> new IllegalArgumentException("Brak odcinka toru: " + trackId));
            double maxAllowed = Math.min(trainType.getMaxSpeedKmh(), track.getTrackType().getMaxSpeedKmh());
            double conditionSpeedFactor = 0.45 + 0.55 * (track.getCondition() / 100.0);
            double damageFactor = track.isDamaged() ? 0.5 : 1.0;
            double effectiveSpeed = Math.max(25.0, maxAllowed * conditionSpeedFactor * damageFactor);
            hours += track.getLengthKm() / effectiveSpeed;
        }
        return hours;
    }

    private Map<String, List<TrackSegment>> buildAdjacencyMap(GameState state, boolean requireElectrified) {
        Map<String, List<TrackSegment>> adjacency = new HashMap<>();
        for (TrackSegment track : state.getTracks()) {
            if (requireElectrified && !track.isElectrified()) {
                continue;
            }
            adjacency.computeIfAbsent(track.getFromCityId(), ignored -> new ArrayList<>()).add(track);
            adjacency.computeIfAbsent(track.getToCityId(), ignored -> new ArrayList<>()).add(track);
        }
        return adjacency;
    }
}
