package com.reservation.booking.dto;

import java.time.LocalTime;

public record AvailableSlot(
        LocalTime start,
        LocalTime end
) {
}
