package com.reservation.booking.exception;

public class InvalidBookingTimeException extends RuntimeException {
    public InvalidBookingTimeException() {
        super("Start time must be before end time");
    }
}
