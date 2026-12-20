package org.example.ronin.serverpackcache;

import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Marker;
import org.apache.logging.log4j.core.Filter;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.filter.AbstractFilter;
import org.apache.logging.log4j.message.Message;

/**
 * Log noise filter: the astrum server pack ships the same sprites in several
 * atlases and models referencing missing particles, which makes vanilla spray
 * hundreds of WARN lines into the log on every reload. Best-effort — if the
 * log4j core API ever changes shape, filtering silently degrades to nothing.
 */
public final class LogNoiseFilter {
	private static final String[] DROP_CONTAINS = {
		"Duplicate sprite",
		"Missing texture references in model",
		"Missing block model: minecraft:builtin/entity",
		"Invalid path in mod resource-pack"
	};

	private static boolean installed;

	private LogNoiseFilter() {
	}

	public static void install() {
		try {
			LoggerContext context = (LoggerContext) LogManager.getContext(false);
			Configuration config = context.getConfiguration();
			AbstractFilter filter = createFilter();
			filter.start();
			config.addFilter(filter);
			config.getRootLogger().addFilter(filter);
			context.updateLoggers();
			installed = true;
			ElinotpohueLogger.LOGGER.info("Log noise filter installed");
		} catch (Throwable t) {
			ElinotpohueLogger.LOGGER.warn("Failed to install log noise filter", t);
		}
	}

	public static boolean isInstalled() {
		return installed;
	}

	private static AbstractFilter createFilter() {
		return new AbstractFilter() {
			@Override
			public Filter.Result filter(org.apache.logging.log4j.core.LogEvent event) {
				return drop(event.getMessage() != null ? event.getMessage().getFormattedMessage() : null);
			}

			@Override
			public Filter.Result filter(org.apache.logging.log4j.core.Logger logger, Level level, Marker marker, String msg, Object... params) {
				return drop(msg);
			}

			@Override
			public Filter.Result filter(org.apache.logging.log4j.core.Logger logger, Level level, Marker marker, Object msg, Throwable t) {
				return drop(msg != null ? msg.toString() : null);
			}

			@Override
			public Filter.Result filter(org.apache.logging.log4j.core.Logger logger, Level level, Marker marker, Message msg, Throwable t) {
				return drop(msg != null ? msg.getFormattedMessage() : null);
			}
		};
	}

	private static Filter.Result drop(String text) {
		if (text == null) {
			return Filter.Result.NEUTRAL;
		}

		for (String needle : DROP_CONTAINS) {
			if (text.contains(needle)) {
				return Filter.Result.DENY;
			}
		}

		return Filter.Result.NEUTRAL;
	}
}
