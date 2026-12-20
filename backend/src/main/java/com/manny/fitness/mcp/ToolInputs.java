package com.manny.fitness.mcp;

import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.TextStyle;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

// Reads the dates and times Claude sends. Tools take them as text, so a bad one gets a clear message.
final class ToolInputs {

    private ToolInputs() {
    }

    static LocalDate mondayOf(LocalDate date) {
        return date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    static LocalDate parseMonday(String weekStart) {
        LocalDate date;
        try {
            date = LocalDate.parse(weekStart.strip());
        } catch (DateTimeException ex) {
            throw new ToolInputException("weekStart must be a date like 2026-12-14");
        }
        if (date.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new ToolInputException("weekStart must be a Monday. %s is a %s, and its week starts on %s."
                    .formatted(date, weekday(date.getDayOfWeek().getValue()), mondayOf(date)));
        }
        return date;
    }

    static LocalTime parseStartTime(String startTime) {
        if (isBlank(startTime)) {
            return null;
        }
        try {
            return LocalTime.parse(startTime.strip());
        } catch (DateTimeException ex) {
            throw new ToolInputException("plan.startTime must be a 24-hour time like 17:15");
        }
    }

    // 1 -> "Monday"
    static String weekday(int dayOfWeek) {
        return DayOfWeek.of(dayOfWeek).getDisplayName(TextStyle.FULL, Locale.ENGLISH);
    }

    static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
