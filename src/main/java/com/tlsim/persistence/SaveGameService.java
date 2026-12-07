package com.tlsim.persistence;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.tlsim.model.City;
import com.tlsim.model.GameConfig;
import com.tlsim.model.GameState;
import com.tlsim.model.RollingStock;
import com.tlsim.model.Route;
import com.tlsim.model.TrackSegment;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public class SaveGameService {
    public static final int CURRENT_FORMAT_VERSION = 1;
    public static final String FILE_EXTENSION = ".tlsim.json";

    private static final Pattern SAFE_SLOT_PATTERN = Pattern.compile("^[a-zA-Z0-9._-]{1,64}$");
    private static final Pattern DISALLOWED_FILENAME_CHARS = Pattern.compile("[^a-zA-Z0-9._-]");

    private final Path savesDirectory;
    private final Gson gson;

    static class SaveFileEnvelope {
        int formatVersion;
        String saveName;
        String savedAtIso;
        GameState state;

        SaveFileEnvelope(int formatVersion, String saveName, String savedAtIso, GameState state) {
            this.formatVersion = formatVersion;
            this.saveName = saveName;
            this.savedAtIso = savedAtIso;
            this.state = state;
        }
    }

    public SaveGameService() {
        this(Paths.get("saves"));
    }

    public SaveGameService(Path savesDirectory) {
        this.savesDirectory = Objects.requireNonNull(savesDirectory, "Ścieżka katalogu zapisów jest wymagana.")
                .toAbsolutePath()
                .normalize();
        this.gson = new GsonBuilder()
                .setPrettyPrinting()
                .serializeNulls()
                .create();
    }

    public SaveSlotInfo saveGame(String saveName, GameState state) throws SaveGameException {
        Objects.requireNonNull(state, "Stan gry do zapisania jest wymagany.");
        String displayName = validateDisplayName(saveName);
        String slotName = sanitizeSlotName(displayName);
        Path targetFile = resolveSlotPath(slotName);

        try {
            Files.createDirectories(savesDirectory);
            Instant now = Instant.now();
            SaveFileEnvelope envelope = new SaveFileEnvelope(
                    CURRENT_FORMAT_VERSION,
                    displayName,
                    now.toString(),
                    state
            );
            String json = gson.toJson(envelope);

            Path tempFile = Files.createTempFile(savesDirectory, slotName + "_", ".tmp");
            try {
                Files.writeString(tempFile, json, StandardCharsets.UTF_8);
                Files.move(tempFile, targetFile, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(tempFile);
            }

            Instant lastModified = Files.getLastModifiedTime(targetFile).toInstant();
            return new SaveSlotInfo(
                    slotName,
                    displayName,
                    targetFile,
                    lastModified,
                    state.getCurrentYear(),
                    state.getBudget(),
                    state.getConfig().getDifficulty().getDisplayName(),
                    CURRENT_FORMAT_VERSION
            );
        } catch (SaveGameException e) {
            throw e;
        } catch (IOException e) {
            throw new SaveGameException("Nie udało się zapisać gry do pliku: " + targetFile.getFileName(), e);
        }
    }

    public GameState loadGame(String slotName) throws SaveGameException {
        Path filePath = resolveExistingSlotPath(slotName);
        return loadGame(filePath);
    }

    public GameState loadGame(Path filePath) throws SaveGameException {
        Objects.requireNonNull(filePath, "Ścieżka pliku zapisu jest wymagana.");
        if (!Files.exists(filePath) || !Files.isRegularFile(filePath)) {
            throw new SaveGameException("Plik zapisu nie istnieje: " + filePath.getFileName());
        }

        try {
            String content = Files.readString(filePath, StandardCharsets.UTF_8);
            if (content.isBlank()) {
                throw new SaveGameException("Plik zapisu jest pusty.");
            }
            SaveFileEnvelope envelope = gson.fromJson(content, SaveFileEnvelope.class);
            validateEnvelope(envelope);
            return envelope.state;
        } catch (SaveGameException e) {
            throw e;
        } catch (JsonParseException e) {
            throw new SaveGameException("Plik zapisu ma uszkodzony format JSON.", e);
        } catch (IOException e) {
            throw new SaveGameException("Nie udało się odczytać pliku zapisu: " + filePath.getFileName(), e);
        }
    }

    public List<SaveSlotInfo> listSaves() throws SaveGameException {
        if (!Files.exists(savesDirectory)) {
            return List.of();
        }
        List<SaveSlotInfo> result = new ArrayList<>();
        try (Stream<Path> files = Files.list(savesDirectory)) {
            List<Path> candidates = files
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(FILE_EXTENSION))
                    .toList();

            for (Path file : candidates) {
                SaveSlotInfo info = tryReadSlotInfo(file);
                if (info != null) {
                    result.add(info);
                }
            }
        } catch (IOException e) {
            throw new SaveGameException("Nie udało się odczytać listy zapisów z katalogu " + savesDirectory, e);
        }

        result.sort(Comparator.comparing(SaveSlotInfo::lastModified).reversed());
        return result;
    }

    public boolean deleteSave(String slotName) throws SaveGameException {
        Path targetFile = resolveExistingSlotPath(slotName);
        try {
            return Files.deleteIfExists(targetFile);
        } catch (IOException e) {
            throw new SaveGameException("Nie udało się usunąć zapisu: " + slotName, e);
        }
    }

    public Path getSavesDirectory() {
        return savesDirectory;
    }

    String sanitizeSlotName(String rawName) throws SaveGameException {
        String trimmed = validateDisplayName(rawName);
        if (trimmed.contains("..") || trimmed.contains("/") || trimmed.contains("\\")) {
            throw new SaveGameException("Nazwa zapisu zawiera niedozwoloną ścieżkę katalogu.");
        }

        String normalized = trimmed.replaceAll("\\s+", "_");
        normalized = DISALLOWED_FILENAME_CHARS.matcher(normalized).replaceAll("");
        normalized = normalized.replaceAll("^\\.+|\\.+$", "");
        if (normalized.length() > 64) {
            normalized = normalized.substring(0, 64);
        }
        if (normalized.isBlank() || !SAFE_SLOT_PATTERN.matcher(normalized).matches()) {
            throw new SaveGameException("Nazwa zapisu nie zawiera poprawnych znaków dla nazwy pliku.");
        }
        return normalized;
    }

    private String validateDisplayName(String rawName) throws SaveGameException {
        if (rawName == null || rawName.isBlank()) {
            throw new SaveGameException("Nazwa zapisu nie może być pusta.");
        }
        return rawName.trim();
    }

    private Path resolveExistingSlotPath(String rawSlotName) throws SaveGameException {
        if (rawSlotName == null || rawSlotName.isBlank()) {
            throw new SaveGameException("Identyfikator zapisu nie może być pusty.");
        }
        String trimmed = rawSlotName.trim();
        if (trimmed.contains("..") || trimmed.contains("/") || trimmed.contains("\\")) {
            throw new SaveGameException("Nieprawidłowy identyfikator zapisu (wykryto niedozwoloną ścieżkę).");
        }
        if (trimmed.endsWith(FILE_EXTENSION)) {
            trimmed = trimmed.substring(0, trimmed.length() - FILE_EXTENSION.length());
        }
        if (!SAFE_SLOT_PATTERN.matcher(trimmed).matches()) {
            throw new SaveGameException("Identyfikator zapisu zawiera niedozwolone znaki: " + rawSlotName);
        }
        return resolveSlotPath(trimmed);
    }

    private Path resolveSlotPath(String safeSlotName) throws SaveGameException {
        Path resolved = savesDirectory.resolve(safeSlotName + FILE_EXTENSION).toAbsolutePath().normalize();
        if (!resolved.startsWith(savesDirectory)) {
            throw new SaveGameException("Odrzucono próbę zapisu poza katalogiem zapisów.");
        }
        return resolved;
    }

    private SaveSlotInfo tryReadSlotInfo(Path file) {
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            SaveFileEnvelope envelope = gson.fromJson(content, SaveFileEnvelope.class);
            validateEnvelope(envelope);
            String fileName = file.getFileName().toString();
            String slotName = fileName.substring(0, fileName.length() - FILE_EXTENSION.length());
            String displayName = (envelope.saveName == null || envelope.saveName.isBlank())
                    ? slotName
                    : envelope.saveName;
            Instant lastModified = Files.getLastModifiedTime(file).toInstant();
            return new SaveSlotInfo(
                    slotName,
                    displayName,
                    file,
                    lastModified,
                    envelope.state.getCurrentYear(),
                    envelope.state.getBudget(),
                    envelope.state.getConfig().getDifficulty().getDisplayName(),
                    envelope.formatVersion
            );
        } catch (Exception ignored) {
            return null;
        }
    }

    private void validateEnvelope(SaveFileEnvelope envelope) throws SaveGameException {
        if (envelope == null) {
            throw new SaveGameException("Plik zapisu jest niekompletny lub uszkodzony.");
        }
        if (envelope.formatVersion < 1 || envelope.formatVersion > CURRENT_FORMAT_VERSION) {
            throw new SaveGameException("Niezgodna wersja formatu zapisu: " + envelope.formatVersion
                    + " (obsługiwana: " + CURRENT_FORMAT_VERSION + ").");
        }
        if (envelope.state == null) {
            throw new SaveGameException("Plik zapisu nie zawiera danych stanu gry.");
        }
        validateGameState(envelope.state);
    }

    private void validateGameState(GameState state) throws SaveGameException {
        try {
            GameConfig config = state.getConfig();
            if (config == null || config.getDifficulty() == null || config.getVictoryCondition() == null) {
                throw new SaveGameException("Zapis ma niekompletną konfigurację gry.");
            }
            if (state.getPhase() == null || state.getStatus() == null || state.getGovernmentVision() == null) {
                throw new SaveGameException("Zapis nie zawiera podstawowego stanu cyklu lub polityki gry.");
            }
            if (state.getCurrentYear() < 1950) {
                throw new SaveGameException("Nieprawidłowy rok rozgrywki w pliku zapisu: " + state.getCurrentYear());
            }
            if (state.getMinistryTrust() < 0 || state.getMinistryTrust() > 100) {
                throw new SaveGameException("Nieprawidłowa wartość zaufania ministerstwa w zapisie.");
            }

            List<City> cities = state.getCities();
            List<TrackSegment> tracks = state.getTracks();
            List<RollingStock> fleet = state.getFleet();
            List<Route> routes = state.getRoutes();
            state.getArchivedGoals();
            state.getTechnologies();
            state.getTenders();
            state.getIncidents();
            state.getYearReports();

            if (cities.isEmpty()) {
                throw new SaveGameException("Zapis nie zawiera żadnych miast na mapie.");
            }

            Set<String> cityIds = new HashSet<>();
            for (City city : cities) {
                if (city == null || isBlank(city.getId()) || isBlank(city.getName())) {
                    throw new SaveGameException("Zapis zawiera nieprawidłową definicję miasta.");
                }
                if (!cityIds.add(city.getId())) {
                    throw new SaveGameException("Zapis zawiera zduplikowany identyfikator miasta: " + city.getId());
                }
                if (city.getPopulation() < 0 || city.getStationLevel() < 1 || city.getStationLevel() > City.MAX_STATION_LEVEL) {
                    throw new SaveGameException("Zapis zawiera nieprawidłowe parametry miasta: " + city.getName());
                }
            }

            Map<String, TrackSegment> tracksById = new HashMap<>();
            for (TrackSegment track : tracks) {
                if (track == null || isBlank(track.getId()) || track.getTrackType() == null || track.getLengthKm() <= 0) {
                    throw new SaveGameException("Zapis zawiera uszkodzoną definicję odcinka toru.");
                }
                if (tracksById.put(track.getId(), track) != null) {
                    throw new SaveGameException("Zapis zawiera zduplikowany identyfikator toru: " + track.getId());
                }
                if (!cityIds.contains(track.getFromCityId()) || !cityIds.contains(track.getToCityId())
                        || track.getFromCityId().equals(track.getToCityId())) {
                    throw new SaveGameException("Odcinek toru " + track.getId() + " odwołuje się do nieprawidłowych miast.");
                }
            }

            Set<String> routeIds = new HashSet<>();
            for (Route route : routes) {
                if (route == null || isBlank(route.getId()) || isBlank(route.getName())
                        || route.getCategory() == null || route.getTariffRate() <= 0) {
                    throw new SaveGameException("Zapis zawiera uszkodzoną definicję połączenia.");
                }
                if (!routeIds.add(route.getId())) {
                    throw new SaveGameException("Zapis zawiera zduplikowany identyfikator połączenia: " + route.getId());
                }
            }

            Set<String> trainIds = new HashSet<>();
            for (RollingStock train : fleet) {
                if (train == null || isBlank(train.getId()) || isBlank(train.getName())
                        || train.getType() == null || train.getAgeYears() < 0) {
                    throw new SaveGameException("Zapis zawiera uszkodzoną definicję taboru.");
                }
                if (!trainIds.add(train.getId())) {
                    throw new SaveGameException("Zapis zawiera zduplikowany identyfikator składu: " + train.getId());
                }
                if (train.isAssigned() && !routeIds.contains(train.getAssignedRouteId())) {
                    throw new SaveGameException("Skład " + train.getId() + " odwołuje się do nieistniejącego połączenia.");
                }
            }

            for (Route route : routes) {
                List<String> routeCities = route.getCityIds();
                List<String> routeTracks = route.getTrackSegmentIds();
                if (routeCities.size() < 2 || routeTracks.size() != routeCities.size() - 1) {
                    throw new SaveGameException("Połączenie " + route.getId() + " ma niespójną liczbę przystanków i odcinków.");
                }
                for (String cityId : routeCities) {
                    if (!cityIds.contains(cityId)) {
                        throw new SaveGameException("Połączenie " + route.getId() + " odwołuje się do nieistniejącego miasta: " + cityId);
                    }
                }
                for (int i = 0; i < routeTracks.size(); i++) {
                    TrackSegment segment = tracksById.get(routeTracks.get(i));
                    if (segment == null || !segment.connects(routeCities.get(i), routeCities.get(i + 1))) {
                        throw new SaveGameException("Połączenie " + route.getId() + " ma niespójny odcinek toru.");
                    }
                }
                for (String trainId : route.getAssignedTrainIds()) {
                    if (!trainIds.contains(trainId)) {
                        throw new SaveGameException("Połączenie " + route.getId() + " odwołuje się do nieistniejącego składu: " + trainId);
                    }
                }
            }
        } catch (SaveGameException e) {
            throw e;
        } catch (NullPointerException | IllegalArgumentException e) {
            throw new SaveGameException("Plik zapisu ma brakujące lub niespójne pola danych.", e);
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
