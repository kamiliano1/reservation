package com.reservation.booking.dto;

import java.time.LocalDate;
import java.util.List;

public record AvailabilityResponse(
        Long resourceId,
        LocalDate date,
        String timezone,
        List<AvailableSlot> availableSlots
) {
}
