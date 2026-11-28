package com.wynnculling;

import net.fabricmc.loader.api.FabricLoader;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * The settings file, {@code config/wynnculling.properties}, read once at startup and rewritten by
 * the config screen.
 *
 * <p>Launchers rewrite their own instance configs on exit, so anything stored there disappears.
 * A file in the game directory survives, and a user can edit it by hand.
 */
public final class WynnConfig {

	public static final String FILE_NAME = "wynnculling.properties";

	private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("wynnculling");

	private static volatile Path file;

	static {
		load();
	}

	private WynnConfig() {}

	/** Read the file and adopt it. Cheap enough to call twice by accident, so it is idempotent. */
	public static synchronized void load() {
		Properties props = new Properties();
		if (file == null) {
			file = resolveFile();
		}
		boolean existed = false;
		if (file != null && Files.exists(file)) {
			existed = true;
			try (InputStream in = Files.newInputStream(file)) {
				props.load(in);
			} catch (Throwable t) {
				LOGGER.warn("[WynnCulling] could not read {}; using defaults", FILE_NAME, t);
			}
		}
		CullSettings.adopt(mode(props), number(props, "decorRange", 64.0),
				number(props, "modelRange", 64.0), bool(props, "probe", false), bool(props, "debug", false));
		if (!existed && file != null) {
			save(CullSettings.mode(), CullSettings.decorRange(), CullSettings.modelRange(),
					CullSettings.probe(), CullSettings.debug());
		}
	}

	/**
	 * Reads {@code mode=} and accepts the older {@code cullAll} / {@code hideAll} booleans, so a
	 * file left over from an earlier build still loads instead of quietly resetting.
	 */
	private static CullSettings.Mode mode(Properties props) {
		String raw = props.getProperty("mode");
		if (raw != null) {
			String v = raw.trim().toUpperCase();
			for (CullSettings.Mode m : CullSettings.Mode.values()) {
				if (m.name().equals(v)) {
					return m;
				}
			}
			switch (v) {
				case "ALL", "AGGRESSIVE" -> {
					return CullSettings.Mode.CULL_ALL;
				}
				case "PLAYERS" -> {
					return CullSettings.Mode.KEEP_PLAYERS;
				}
				// "OFF" and "SELECTIVE" are the same thing: identity and range rules, no
				// blanket drop. Earlier builds spelled the default "OFF".
				case "OFF" -> {
					return CullSettings.Mode.SELECTIVE;
				}
				default -> {
					LOGGER.warn("[WynnCulling] unknown mode '{}' in {}; using CULL_ALL", raw, FILE_NAME);
				}
			}
		}
		if (bool(props, "cullAll", false)) {
			return CullSettings.Mode.CULL_ALL;
		}
		if (bool(props, "hideAll", false)) {
			return CullSettings.Mode.KEEP_PLAYERS;
		}
		return CullSettings.Mode.CULL_ALL;
	}

	/** Rewrite the file with a readable header, so a hand edit next to it still makes sense. */
	public static synchronized void save(CullSettings.Mode mode, double decorRange, double modelRange,
			boolean probe, boolean debug) {
		if (file == null) {
			file = resolveFile();
		}
		if (file == null) {
			return;
		}
		String text = """
				# WynnCulling. The in-game screen rewrites this file; a hand edit is read at next
				# launch.
				#
				# mode=CULL_ALL      every shadow caster except you (default)
				# mode=SELECTIVE     identity rules plus the ranges below
				# mode=KEEP_PLAYERS  real players keep shadows, the rest are dropped
				#
				# decorRange  blocks before a stand, item/text/block display, frame or painting
				#             stops casting a shadow. SELECTIVE only.
				# modelRange  same, for the custom models Wynncraft builds out of mobs: mounts,
				#             dragons, chickens, pets, crafting stations.
				# probe       log fps and skip counts every 5 seconds.
				# debug       log what would be culled and cull nothing.

				mode=%s
				decorRange=%.1f
				modelRange=%.1f
				probe=%s
				debug=%s
				""".formatted(mode.name(), decorRange, modelRange, probe, debug);
		try (OutputStream out = Files.newOutputStream(file)) {
			out.write(text.getBytes(StandardCharsets.UTF_8));
		} catch (Throwable t) {
			LOGGER.warn("[WynnCulling] could not write {}", FILE_NAME, t);
		}
	}

	public static Path path() {
		return file;
	}

	private static Path resolveFile() {
		try {
			return FabricLoader.getInstance().getConfigDir().resolve(FILE_NAME);
		} catch (Throwable t) {
			LOGGER.warn("[WynnCulling] no config dir available; settings are defaults", t);
			return null;
		}
	}

	private static boolean bool(Properties props, String key, boolean fallback) {
		String v = props.getProperty(key);
		return v == null ? fallback : Boolean.parseBoolean(v.trim());
	}

	private static double number(Properties props, String key, double fallback) {
		String v = props.getProperty(key);
		if (v == null) {
			return fallback;
		}
		try {
			return Double.parseDouble(v.trim());
		} catch (NumberFormatException e) {
			return fallback;
		}
	}
}
