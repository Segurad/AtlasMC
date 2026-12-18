package de.atlasmc.core.log;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import de.atlasmc.log.Log;
import de.atlasmc.log.LogHandler;
import de.atlasmc.util.Pair;

public class CoreLogHandler implements LogHandler {

	/**
	 * Loggers by group and name so settings like {@link Log#sendToConsole(boolean)} are shared
	 * between all holders of a logger. Keyed by group and name.
	 * Loggers are weakly referenced and removed once no longer used.
	 */
	private final Map<Pair<String, String>, LoggerRef> loggers = new ConcurrentHashMap<>();
	private final ReferenceQueue<CoreLog> queue = new ReferenceQueue<>();

	@Override
	public Log getLogger(Class<?> clazz, String group) {
		return getLogger(clazz.getSimpleName(), group);
	}

	@Override
	public Log getLogger(String name, String group) {
		Objects.requireNonNull(name, "name");
		Objects.requireNonNull(group, "group");
		removeStaleLoggers();
		final Pair<String, String> key = Pair.of(group, name);
		while (true) {
			LoggerRef ref = loggers.get(key);
			if (ref != null) {
				CoreLog log = ref.get();
				if (log != null)
					return log;
			}
			CoreLog log = new CoreLog(name, getLog4jLogger(group));
			LoggerRef newRef = new LoggerRef(key, log, queue);
			boolean added = ref == null ? loggers.putIfAbsent(key, newRef) == null : loggers.replace(key, ref, newRef);
			if (added)
				return log;
			// lost race against another thread retry with its logger
		}
	}

	private void removeStaleLoggers() {
		LoggerRef ref;
		while ((ref = (LoggerRef) queue.poll()) != null)
			loggers.remove(ref.key, ref);
	}

	private Logger getLog4jLogger(String name) {
		return LogManager.getLogger(name);
	}

	private static final class LoggerRef extends WeakReference<CoreLog> {

		private final Pair<String, String> key;

		public LoggerRef(Pair<String, String> key, CoreLog referent, ReferenceQueue<? super CoreLog> queue) {
			super(referent, queue);
			this.key = key;
		}

	}

}
