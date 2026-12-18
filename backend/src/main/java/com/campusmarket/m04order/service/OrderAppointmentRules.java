package com.campusmarket.m04order.service;

import java.time.LocalDateTime;

/** Input checks only; the caller supplies server time for each operation. */
public final class OrderAppointmentRules {
    private OrderAppointmentRules() {
    }

    public static void validateForCreation(LocalDateTime appointment, String place,
                                           LocalDateTime now) {
        requireTime(appointment, now);
        if (!appointment.isAfter(now)) {
            throw new IllegalArgumentException("Appointment must be in the future");
        }
        if (place == null || place.isBlank() || place.length() > 100) {
            throw new IllegalArgumentException("Appointment place must contain 1 to 100 characters");
        }
    }

    /** An expired request conflicts with acceptance; do not mutate its status. */
    public static void validateForAcceptance(LocalDateTime appointment, LocalDateTime now) {
        requireTime(appointment, now);
        if (!appointment.isAfter(now)) {
            throw new IllegalStateException("Appointment has already arrived or expired");
        }
    }

    private static void requireTime(LocalDateTime appointment, LocalDateTime now) {
        if (appointment == null || now == null) {
            throw new IllegalArgumentException("Appointment and current time are required");
        }
    }
}
