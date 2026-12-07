package com.tlsim.persistence;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.tlsim.model.GameState;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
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
            if (envelope == null || envelope.state == null) {
                throw new SaveGameException("Plik zapisu nie zawiera poprawnego stanu gry.");
            }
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
            if (envelope == null || envelope.state == null || envelope.state.getConfig() == null
                    || envelope.state.getConfig().getDifficulty() == null) {
                return null;
            }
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
}
