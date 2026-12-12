package com.reservation.booking.exception;

import java.util.List;


public class InvalidSortException extends RuntimeException {

    public InvalidSortException(List<String> fields, String providedField) {
        super("Provided wrong 'sort' field: '" + providedField + "'. Allowed sort fields: " + String.join(", ", fields) + ".");
    }
}
