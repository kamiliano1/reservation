package com.reservation.resource.exception;

public class InvalidOpeningHoursException extends RuntimeException {
    public InvalidOpeningHoursException() {
        super("Opening time must be before close time");
    }
}
