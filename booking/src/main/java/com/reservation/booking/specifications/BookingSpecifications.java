package com.reservation.booking.specifications;

import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import org.springframework.data.jpa.domain.Specification;

public final class BookingSpecifications {
    private BookingSpecifications() {
    }

    public static Specification<Booking> hasUserId(String userId) {
        return (root, query, criteriaBuilder) ->
                userId == null ? null : criteriaBuilder.equal(root.get("userId"), userId);
    }

    public static Specification<Booking> hasResourceId(Long resourceId) {
        return (root, query, criteriaBuilder) ->
                resourceId == null ? null : criteriaBuilder.equal(root.get("resourceId"), resourceId);
    }

    public static Specification<Booking> hasStatus(BookingStatus status) {
        return (root, query, criteriaBuilder) ->
                status == null ? null : criteriaBuilder.equal(root.get("status"), status);
    }
}
