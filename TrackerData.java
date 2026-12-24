package io.github.kistentracker;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;

import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Zaehlerstand und Einstellungen, gespeichert in config/kistentracker.json. */
final class TrackerData {
	private static final Logger LOGGER = LoggerFactory.getLogger("kistentracker");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("kistentracker.json");

	long normal;
	long booster;
	long dayCount;
	String day = "";
	boolean hud = true;
	int x = 5;
	int y = 5;
	/** Nur in dieser Welt zaehlen; null bedeutet alle Welten. */
	String world;

	static TrackerData load() {
		if (Files.exists(FILE)) {
			try {
				TrackerData loaded = GSON.fromJson(Files.readString(FILE), TrackerData.class);
				if (loaded != null) {
					return loaded;
				}
			} catch (IOException | JsonParseException e) {
				LOGGER.error("Zaehlerstand konnte nicht gelesen werden", e);
				try {
					// Kaputte Datei aufheben statt sie beim naechsten Speichern zu ueberschreiben.
					Files.copy(FILE, FILE.resolveSibling("kistentracker.defekt.json"), StandardCopyOption.REPLACE_EXISTING);
				} catch (IOException copyError) {
					LOGGER.error("Sicherung fehlgeschlagen", copyError);
				}
			}
		}
		return new TrackerData();
	}

	long total() {
		return normal + booster;
	}

	long today() {
		return LocalDate.now().toString().equals(day) ? dayCount : 0;
	}

	void add(boolean isBooster) {
		dayCount = today() + 1;
		day = LocalDate.now().toString();
		if (isBooster) {
			booster++;
		} else {
			normal++;
		}
		save();
	}

	void reset() {
		normal = 0;
		booster = 0;
		dayCount = 0;
		save();
	}

	void save() {
		try {
			Files.createDirectories(FILE.getParent());
			Path temp = FILE.resolveSibling("kistentracker.json.tmp");
			Files.writeString(temp, GSON.toJson(this));
			Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			LOGGER.error("Zaehlerstand konnte nicht gespeichert werden", e);
		}
	}
}
