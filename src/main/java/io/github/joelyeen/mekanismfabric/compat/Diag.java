package io.github.joelyeen.mekanismfabric.compat;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lightweight, rate-limited diagnostic logger. Silent in production unless started with {@code -Dmekanism.diag=true};
 * active in development environments. Hot paths should check {@link #isEnabled()} before computing expensive arguments.
 */
public final class Diag {

    private static final Logger LOGGER = LoggerFactory.getLogger("mekanism/compat");
    private static final Map<String, AtomicLong> COUNTS = new ConcurrentHashMap<>();
    private static final Map<String, long[]> EVENTS = new ConcurrentHashMap<>();

    private static final boolean ENABLED = Boolean.getBoolean("mekanism.diag")
            || FabricLoader.getInstance().isDevelopmentEnvironment();

    private Diag() {
    }

    public static boolean isEnabled() {
        return ENABLED;
    }

    /** Logs user-triggered diagnostics: first 30 per key, then at most one per second per key. */
    public static void event(String key, String message, Object... args) {
        if (!ENABLED) {
            return;
        }
        long[] state = EVENTS.computeIfAbsent(key, k -> new long[2]);
        long now = System.currentTimeMillis();
        long index;
        synchronized (state) {
            state[0]++;
            index = state[0];
            if (index > 30 && now - state[1] < 1000L) {
                return;
            }
            state[1] = now;
        }
        LOGGER.info("[mekanism-diag] {} (#{}) {}", key, index, format(message, args));
    }

    /** Logs repetitive call-path diagnostics: first 6 per key, then every 400th call. */
    public static void log(String key, String message, Object... args) {
        if (!ENABLED) {
            return;
        }
        long count = COUNTS.computeIfAbsent(key, k -> new AtomicLong()).incrementAndGet();
        if (count <= 6 || count % 400 == 0) {
            LOGGER.info("[mekanism-diag] {} (#{}) {}", key, count, format(message, args));
        }
    }

    private static String format(String message, Object... args) {
        if (args == null || args.length == 0) {
            return message;
        }
        StringBuilder sb = new StringBuilder(message.length() + 32);
        int arg = 0;
        int cursor = 0;
        int next;
        while ((next = message.indexOf("{}", cursor)) >= 0) {
            sb.append(message, cursor, next);
            if (arg < args.length) {
                sb.append(String.valueOf(args[arg++]));
            } else {
                sb.append("{}");
            }
            cursor = next + 2;
        }
        sb.append(message, cursor, message.length());
        if (arg < args.length) {
            sb.append(' ');
            for (int i = arg; i < args.length; i++) {
                if (i > arg) {
                    sb.append(' ');
                }
                sb.append(String.valueOf(args[i]));
            }
        }
        return sb.toString();
    }
}
