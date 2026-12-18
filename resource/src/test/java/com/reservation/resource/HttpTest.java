package com.reservation.resource;

import com.reservation.resource.dto.ResourceResponse;
import com.reservation.resource.entity.Resource;
import com.reservation.resource.entity.ResourceType;
import com.reservation.resource.repository.ResourceRepository;
import org.assertj.core.api.InstanceOfAssertFactories;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import tools.jackson.databind.ObjectMapper;

import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public class HttpTest {
    @Autowired
    MockMvcTester tester;

    @Autowired
    ResourceRepository repository;

    @Autowired
    ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    private MvcTestResult testResult(Long id) {
        return tester.get()
                .uri("/api/resources/" + id)
                .contentType(MediaType.APPLICATION_JSON)
                .exchange();
    }

    private MvcTestResult testResult(String requestBody) {
        return tester.post()
                .uri("/api/resources")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody)
                .exchange();
    }

    private String body(String field, Object value) {
        Map<String, Object> map = new HashMap<>();
        map.put("name", "John");
        map.put("type", ResourceType.DESK);
        map.put("hourlyPrice", BigDecimal.valueOf(100));
        map.put("openTime", "10:00");
        map.put("closeTime", "15:00");
        map.put("timezone", "UTC");
        map.put(field, value);
        return objectMapper.writeValueAsString(map);
    }

    private String bodyWith(String name,
                            ResourceType type,
                            BigDecimal hourlyPrice,
                            String openTime,
                            String closeTime,
                            String timezone
    ) {
        Map<String, Object> map = new HashMap<>();
        map.put("name", name);
        map.put("type", type);
        map.put("hourlyPrice", hourlyPrice);
        map.put("openTime", openTime);
        map.put("closeTime", closeTime);
        map.put("timezone", timezone);
        return objectMapper.writeValueAsString(map);
    }

    private Resource resource() {
        Resource resource = new Resource();
        resource.setTimezone("UTC");
        resource.setName("Conference Room");
        resource.setType(ResourceType.DESK);
        resource.setHourlyPrice(BigDecimal.valueOf(100.00));
        resource.setOpenTime(LocalTime.parse("10:00"));
        resource.setCloseTime(LocalTime.parse("15:00"));
        return resource;
    }

    private Resource resource(String openTime, String closeTime, String timezone) {
        Resource resource = new Resource();
        resource.setTimezone(timezone);
        resource.setName("Conference Room");
        resource.setType(ResourceType.DESK);
        resource.setHourlyPrice(BigDecimal.valueOf(100.00));
        resource.setOpenTime(LocalTime.parse(openTime));
        resource.setCloseTime(LocalTime.parse(closeTime));
        return resource;
    }

    @Test
    void returns200ForValidReservationId() {
        // given

        Resource resource = repository.save(resource());
        // when
        MvcTestResult result = testResult(resource.getId());
        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        ResourceResponse response = assertThat(result)
                .bodyJson()
                .convertTo(ResourceResponse.class)
                .actual();
        assertThat(response.id()).isEqualTo(resource.getId());
        assertThat(response.name()).isEqualTo(resource.getName());
        assertThat(response.hourlyPrice()).isEqualByComparingTo(resource.getHourlyPrice());
        assertThat(response.openTime()).isEqualTo(resource.getOpenTime());
        assertThat(response.closeTime()).isEqualTo(resource.getCloseTime());
        assertThat(response.timezone()).isEqualTo(resource.getTimezone());
    }

    @Test
    void returns201ForValidReservation() {
        // given + when
        MvcTestResult result = testResult(bodyWith("Conference Room",
                ResourceType.DESK, BigDecimal.valueOf(100),
                "10:00", "15:00", "UTC"));
        // then

        assertThat(result).hasStatus(HttpStatus.CREATED);
        ResourceResponse response = assertThat(result)
                .bodyJson()
                .convertTo(ResourceResponse.class)
                .actual();
        Resource created = repository.findAll().getFirst();
        assertThat(response.id()).isEqualTo(created.getId());
        assertThat(response.name()).isEqualTo(created.getName());
        assertThat(response.hourlyPrice()).isEqualByComparingTo(created.getHourlyPrice());
        assertThat(response.openTime()).isEqualTo(created.getOpenTime());
        assertThat(response.closeTime()).isEqualTo(created.getCloseTime());
        assertThat(response.timezone()).isEqualTo(created.getTimezone());
        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        assertThat(location).endsWith("/api/resources/" + created.getId());
        assertThat(repository.findAll()).hasSize(1);

    }

    @Test
    void returns400ForInvalidReservation() {
        // given + when
        Long id = 99999L;
        MvcTestResult result = testResult(id);
        // then
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains(id.toString());
        assertThat(repository.findAll()).isEmpty();
    }

    @Test
    void returns400ForWrongOpeningHours() {
        // given + when
        Long id = 99999L;
        MvcTestResult result = testResult(id);
        // then
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains(id.toString());
        assertThat(repository.findAll()).isEmpty();
    }

    static Stream<Arguments> invalidFields() {
        return Stream.of(
                Arguments.of("name", null, "name"),
                Arguments.of("name", "x".repeat(101), "name"),
                Arguments.of("type", null, "type"),
                Arguments.of("hourlyPrice", null, "hourlyPrice"),
                Arguments.of("hourlyPrice", 1000000, "hourlyPrice"),
                Arguments.of("hourlyPrice", -300, "hourlyPrice"),
                Arguments.of("openTime", null, "openTime"),
                Arguments.of("closeTime", null, "closeTime"),
                Arguments.of("timezone", null, "timezone")
        );
    }

    @ParameterizedTest(name = "wrongField={0}, value={1}, expectedField={2}")
    @MethodSource("invalidFields")
    void returnsValidationErrorForInvalidField(String wrongField, Object value, String expectedField) {
        // given + when
        MvcTestResult result = testResult(body(wrongField, value));
        // then
        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.errors")
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsOnlyKeys(expectedField);

    }

    @ParameterizedTest(name = "wrongField={0}, value={1}, expectedDetail={2}")
    @CsvSource(value = {
            "openTime,        17:00,  Opening time must be before close time",
            "timezone,    EuropeUTC,  Provided wrong zone for resources: EuropeUTC",
    })
    void returnsDetailsForInvalidField(String wrongField, Object value, String expectedDetail) {
        // given + when
        MvcTestResult result = testResult(body(wrongField, value));
        // then
        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(expectedDetail);
    }

}
