package com.reservation.booking.controller;

import com.reservation.booking.dto.AvailabilityResponse;
import com.reservation.booking.dto.BookingRequest;
import com.reservation.booking.dto.BookingResponse;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.service.BookingService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/bookings")
@RequiredArgsConstructor
public class BookingController {
    private final BookingService bookingService;

    @GetMapping("/{id}")
    public BookingResponse get(@PathVariable Long id) {
        return bookingService.findById(id);
    }


    @GetMapping("/availability")
    public AvailabilityResponse getAvailability(@RequestParam Long resourceId,
                                                @RequestParam LocalDate date) {
        return bookingService.getAvailability(resourceId, date);
    }

    @GetMapping
    public Page<BookingResponse> list(@RequestParam(required = false) String userId,
                                      @RequestParam(required = false) Long resourceId,
                                      @RequestParam(required = false) BookingStatus status,
                                      @PageableDefault(size = 20, sort = {"startTime", "id"}) Pageable pageable) {
        return bookingService.search(userId, resourceId, status, pageable);

    }

    @PostMapping
    public ResponseEntity<BookingResponse> create(@Valid @RequestBody BookingRequest request) {
        BookingResponse created = bookingService.create(request);
        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        bookingService.cancel(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/confirm")
    public ResponseEntity<BookingResponse> confirm(@PathVariable Long id) {
        return ResponseEntity.ok(bookingService.confirm(id));
    }
}
