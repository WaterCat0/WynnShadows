package com.wynnshadows;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/**
 * {@code config/wynnshadows.properties}: two numbers, read at startup and rewritten by the screen.
 *
 * <p>A file in the game directory rather than a launcher-managed config, so it survives a launcher
 * rewrite and can be edited by hand.
 */
public final class WynnShadowsConfig {

	public static final String FILE_NAME = "wynnshadows.properties";

	/** Resolved and unusable. Distinct from null, which means "not resolved yet". */
	private static final Path NO_FILE = Paths.get("");

	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("wynnshadows");

	private static volatile Path file;

	private WynnShadowsConfig() {}

	/** Read the file and adopt it, or write defaults if it is missing. Idempotent. */
	public static synchronized void load() {
		if (!configFile()) {
			return;
		}
		Properties props = new Properties();
		boolean existed = Files.exists(file);
		if (existed) {
			try (InputStream in = Files.newInputStream(file)) {
				props.load(in);
			} catch (Throwable t) {
				LOGGER.warn("[WynnShadows] could not read {}; using defaults", FILE_NAME, t);
			}
		}
		CullSettings.adopt(number(props, "playerRange"), number(props, "decorRange"));
		if (!existed) {
			CullSettings.save();
		}
	}

	/** Rewrite the file, with a header so a hand edit next to it still makes sense. */
	public static synchronized void save(double playerRange, double decorRange) {
		if (!configFile()) {
			return;
		}
		String text = """
				# WynnShadows. The in-game screen rewrites this file; a hand edit is read at the
				# next launch. Both values are in blocks: 0 to 256. 0 drops the shadow for that
				# whole group. 257 is the top stop, shown as inf: it turns the mod off, so nothing
				# is dropped at any distance. A caster past its range loses its shadow, one closer
				# keeps it. You and your mount always keep yours.
				#
				# playerRange  other players
				# decorRange   everything else: NPCs, mobs, custom models, displays, frames

				playerRange=%.1f
				decorRange=%.1f
				""".formatted(playerRange, decorRange);
		try (OutputStream out = Files.newOutputStream(file)) {
			out.write(text.getBytes(StandardCharsets.UTF_8));
		} catch (Throwable t) {
			LOGGER.warn("[WynnShadows] could not write {}", FILE_NAME, t);
		}
	}

	/**
	 * Resolves once and reports whether there is a usable path. A failure is remembered as
	 * {@link #NO_FILE} rather than retried per call, so a missing config dir does not turn every
	 * settings change into a loader exception.
	 */
	private static boolean configFile() {
		if (file != null) {
			return file != NO_FILE;
		}
		try {
			file = FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
		} catch (Throwable t) {
			LOGGER.warn("[WynnShadows] no config dir available; settings are not saved", t);
			file = NO_FILE;
			return false;
		}
		return true;
	}

	/** A missing or unparsable value is NaN, which keeps the default in {@link CullSettings}. */
	private static double number(Properties props, String key) {
		String v = props.getProperty(key);
		if (v == null) {
			return Double.NaN;
		}
		try {
			return Double.parseDouble(v.trim());
		} catch (NumberFormatException e) {
			return Double.NaN;
		}
	}
}
