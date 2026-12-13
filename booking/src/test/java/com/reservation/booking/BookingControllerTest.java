package com.reservation.booking;

import com.reservation.booking.clients.ResourceLookup;
import com.reservation.booking.dto.BookingRequest;
import com.reservation.booking.dto.BookingResponse;
import com.reservation.booking.entity.Booking;
import com.reservation.booking.entity.BookingStatus;
import com.reservation.booking.repository.BookingRepository;
import com.reservation.booking.service.BookingService;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

import java.io.UnsupportedEncodingException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public class BookingControllerTest {

    @Autowired
    MockMvcTester tester;

    @Autowired
    Helper helper;

    @Autowired
    BookingRepository repository;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @ParameterizedTest(name = "{0} -> {1}")
    @CsvSource(delimiter = '|', value = {
            "/api/bookings?status=UNCONFIRMED | 400 | UNCONFIRMED",
            "/api/bookings/abc                | 400 | abc",
            "/api/bookings/9999999999         | 404 | 9999999999",
            "/api/bookings?sort=rentTime      | 400 | rentTime",
    })
    void returnsErrorForInvalidRequest(String uri, int status, String expectedFragment) {
        MvcTestResult result = tester.get()
                .uri(uri)
                .exchange();
        assertThat(result).hasStatus(status);
        assertThat(result).bodyJson()
                .extractingPath("$.detail")
                .asString()
                .contains(expectedFragment);
    }

    @Test
    void returnsPageWithBookingInExpectedShape() {
        repository.save(helper.booking("John", 3L, BookingStatus.CONFIRMED));
        MvcTestResult result = tester.get()
                .uri("/api/bookings")
                .exchange();
        assertThat(result).hasStatus(HttpStatus.OK);
        var body = assertThat(result).bodyJson();
        body.extractingPath("$.content")
                .asInstanceOf(InstanceOfAssertFactories.LIST)
                .hasSize(1);
        body.extractingPath("$.content[0].userId")
                .asString()
                .isEqualTo("John");
        body.extractingPath("$.page.totalElements")
                .isEqualTo(1);
        body.extractingPath("$.page.size")
                .isEqualTo(20);
    }
}
