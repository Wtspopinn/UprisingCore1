package com.uprisingmc.core.util;

/**
 * Utility class for parsing duration strings (e.g. "1d", "3h", "30m")
 * and formatting millisecond durations into human-readable strings.
 */
public final class TimeUtil {

    public static final long PERMANENT = -1L;

    private TimeUtil() {}

    /**
     * Parse a duration string into milliseconds.
     * Supported formats: 10s, 10m, 1h, 1d, 7d, permanent/perm/-1
     * Returns -1 (PERMANENT) for permanent bans.
     * Returns -2 on parse failure.
     */
    public static long parseDuration(String input) {
        if (input == null || input.isBlank()) return -2;
        String s = input.trim().toLowerCase();

        if (s.equals("permanent") || s.equals("perm") || s.equals("-1")) {
            return PERMANENT;
        }

        try {
            if (s.endsWith("s")) {
                return Long.parseLong(s.substring(0, s.length() - 1)) * 1000L;
            } else if (s.endsWith("m")) {
                return Long.parseLong(s.substring(0, s.length() - 1)) * 60_000L;
            } else if (s.endsWith("h")) {
                return Long.parseLong(s.substring(0, s.length() - 1)) * 3_600_000L;
            } else if (s.endsWith("d")) {
                return Long.parseLong(s.substring(0, s.length() - 1)) * 86_400_000L;
            } else if (s.endsWith("w")) {
                return Long.parseLong(s.substring(0, s.length() - 1)) * 604_800_000L;
            } else {
                return Long.parseLong(s) * 1000L;
            }
        } catch (NumberFormatException e) {
            return -2;
        }
    }

    /**
     * Format a duration in milliseconds to a human-readable string.
     * e.g. 90061000 → "1d 1h 1m 1s"
     */
    public static String formatDuration(long millis) {
        if (millis == PERMANENT) return "Permanent";
        if (millis <= 0) return "0s";

        long seconds = millis / 1000;
        long days    = seconds / 86400;
        seconds %= 86400;
        long hours   = seconds / 3600;
        seconds %= 3600;
        long minutes = seconds / 60;
        seconds %= 60;

        StringBuilder sb = new StringBuilder();
        if (days > 0)    sb.append(days).append("d ");
        if (hours > 0)   sb.append(hours).append("h ");
        if (minutes > 0) sb.append(minutes).append("m ");
        if (seconds > 0 || sb.isEmpty()) sb.append(seconds).append("s");

        return sb.toString().trim();
    }

    /**
     * Format remaining time from an expiry timestamp (ms since epoch).
     * Returns "Expired" if the timestamp has passed.
     */
    public static String formatRemaining(long expiryMs) {
        if (expiryMs == PERMANENT) return "Permanent";
        long remaining = expiryMs - System.currentTimeMillis();
        if (remaining <= 0) return "Expired";
        return formatDuration(remaining);
    }

    /**
     * Check if a ban with the given expiry timestamp is still active.
     */
    public static boolean isActive(long expiryMs) {
        if (expiryMs == PERMANENT) return true;
        return System.currentTimeMillis() < expiryMs;
    }

    /**
     * Calculate expiry timestamp from duration millis.
     * Returns PERMANENT if durationMs == PERMANENT.
     */
    public static long toExpiry(long durationMs) {
        if (durationMs == PERMANENT) return PERMANENT;
        return System.currentTimeMillis() + durationMs;
    }

    /** Convert seconds to a MM:SS string */
    public static String toMMSS(int totalSeconds) {
        int m = totalSeconds / 60;
        int s = totalSeconds % 60;
        return String.format("%02d:%02d", m, s);
    }
}
