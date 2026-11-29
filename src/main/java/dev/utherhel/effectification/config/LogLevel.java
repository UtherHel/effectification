package dev.utherhel.effectification.config;

import java.util.Locale;

public enum LogLevel {
    NONE,
    ERRORS,
    WARNINGS,
    ALL;

    public boolean shouldLogError() {
        return this != NONE;
    }

    public boolean shouldLogWarning() {
        return this == WARNINGS || this == ALL;
    }

    public boolean shouldLogInfo() {
        return this == ALL;
    }

    /** The level named by {@code value} (case does not matter), or null when it is none of them. */
    public static LogLevel parse(String value) {
        if (value == null) return null;
        try {
            return valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
