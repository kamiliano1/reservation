package com.reservation.booking.service;

import com.reservation.booking.clients.ResourceLookup;
import com.reservation.booking.dto.*;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.exception.*;
import com.reservation.booking.repository.BookingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

import static com.reservation.booking.specifications.BookingSpecifications.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingService {

    private final BookingRepository repository;
    private final ResourceLookup resourceLookup;
    private static final List<String> ALLOWED_SORT_FIELDS = List.of("startTime", "endTime", "status", "id");
    private static final List<BookingStatus> AVAILABLE_ACTIVE_STATUSES = List.of(BookingStatus.PENDING, BookingStatus.CONFIRMED);

    private void validateTime(BookingRequest request) {
        if (!request.startTime().isBefore(request.endTime())) {
            throw new InvalidBookingTimeException();
        }
    }

    private void validateSort(Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!ALLOWED_SORT_FIELDS.contains(order.getProperty())) {
                throw new InvalidSortException(ALLOWED_SORT_FIELDS, order.getProperty());
            }
        }
    }

    @Transactional
    public AvailabilityResponse getAvailability(Long resourceId, LocalDate date) {
        ResourceDto resource = resourceLookup.getResource(resourceId);
        ZoneId timezone = ZoneId.of(resource.timezone());
        Instant beginning = date.atStartOfDay(timezone).toInstant();
        Instant end = date.plusDays(1).atStartOfDay(timezone).toInstant();
        List<AvailableSlot> availableSlots = new ArrayList<>();
        List<Booking> bookings = repository.findActiveInRange(resourceId, AVAILABLE_ACTIVE_STATUSES, beginning, end);
        LocalTime index = resource.openTime();
        for (Booking booking : bookings) {
            LocalTime bookingStart = booking.getStartTime().atZone(timezone).toLocalTime();
            LocalTime bookingEnd = booking.getEndTime().atZone(timezone).toLocalTime();
            if (bookingStart.isAfter(index)) {
                availableSlots.add(new AvailableSlot(index, bookingStart));
            }
            index = bookingEnd;
        }
        if (index.isBefore(resource.closeTime())) {
            availableSlots.add(new AvailableSlot(index, resource.closeTime()));
        }
        return new AvailabilityResponse(resourceId, date, timezone.toString(), availableSlots);
    }

    private void applyRequest(Booking booking, BookingRequest request) {
        booking.setResourceId(request.resourceId());
        booking.setUserId(request.userId());
        booking.setStartTime(request.startTime());
        booking.setEndTime(request.endTime());
        booking.setStatus(BookingStatus.PENDING);
    }

    private void validateOpeningHours(BookingRequest request, ResourceDto resource) {

        ZoneId zone = ZoneId.of(resource.timezone());
        ZonedDateTime start = request.startTime().atZone(zone);
        LocalDate startDate = start.toLocalDate();
        LocalTime startTime = start.toLocalTime();
        ZonedDateTime end = request.endTime().atZone(zone);
        LocalDate endDate = end.toLocalDate();
        LocalTime endTime = end.toLocalTime();
        if (!startDate.isEqual(endDate)) {
            throw new BookingNotSameDayException();
        }
        if (startTime.isBefore(resource.openTime()) || endTime.isAfter(resource.closeTime())) {
            throw new BookingOutsideOpeningHoursException(resource.openTime(), resource.closeTime(), resource.timezone());
        }
    }

    public BookingResponse create(BookingRequest request) {
        validateTime(request);
        ResourceDto resource = resourceLookup.getResource(request.resourceId());
        validateOpeningHours(request, resource);
        Booking booking = new Booking();
        applyRequest(booking, request);
        try {
            Booking saved = repository.saveAndFlush(booking);
            return BookingResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getMostSpecificCause().getMessage().contains("no_overlapping_bookings")) {
                throw new BookingConflictException();
            }
            throw ex;
        } catch (PessimisticLockingFailureException ex) {
            log.warn("Concurrency creating, try again {}", ex.getMessage());
            throw new BookingConflictException();
        }
    }

    @Transactional(readOnly = true)
    public BookingResponse findById(Long id) {
        Booking booking = repository.findById(id)
                .orElseThrow(() -> new BookingNotFoundException(id));
        return BookingResponse.from(booking);
    }

    @Transactional
    public void cancel(Long id) {
        Booking booking = repository.findById(id)
                .orElseThrow(() -> new BookingNotFoundException(id));
        BookingStatus status = booking.getStatus();
        if (!status.isActive()) {
            throw new BookingNotCancellableException(status);
        }
        booking.setStatus(BookingStatus.CANCELLED);
    }

    @Transactional
    public BookingResponse confirm(Long id) {
        Booking booking = repository.findById(id)
                .orElseThrow(() -> new BookingNotFoundException(id));
        BookingStatus status = booking.getStatus();
        if (!status.isPending()) {
            throw new BookingNotConfirmableException(status);
        }
        booking.setStatus(BookingStatus.CONFIRMED);
        return BookingResponse.from(booking);
    }

    public List<BookingResponse> findAll() {
        return repository.findAll()
                .stream()
                .map(BookingResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Page<BookingResponse> search(String userId,
                                        Long resourceId,
                                        BookingStatus status,
                                        Pageable pageable) {
        validateSort(pageable);
        Sort sort = pageable.getSort().and(Sort.by("id"));
        Pageable pageableWithId = PageRequest.of(pageable.getPageNumber(),
                pageable.getPageSize(), sort);
        Specification<Booking> spec = Specification.allOf(hasUserId(userId), hasResourceId(resourceId), hasStatus(status));
        return repository.findAll(spec, pageableWithId).map(BookingResponse::from);
    }
}
