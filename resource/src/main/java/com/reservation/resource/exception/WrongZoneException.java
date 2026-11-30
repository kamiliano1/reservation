package com.reservation.resource.exception;

public class WrongZoneException extends RuntimeException {
    public WrongZoneException(String zone) {
        super("Provided wrong zone for resources: " + zone);
    }
}
