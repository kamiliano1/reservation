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

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.datasource.username=test",
        "spring.datasource.password=test",
        "spring.datasource.url=jdbc:postgresql://localhost:1/test",
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
public class ResourceHttpTest {
    @Autowired
    MockMvcTester tester;

    @Autowired
    ResourceRepository repository;

    @Autowired
    ObjectMapper objectMapper;

    Long WRONG_ID = 9999999L;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    private MvcTestResult testGet(Long id) {
        return tester.get()
                .uri("/api/resources/" + id)
                .exchange();
    }

    private MvcTestResult testPost(String requestBody) {
        return tester.post()
                .uri("/api/resources")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody)
                .exchange();
    }

    private MvcTestResult testDelete(Long id) {
        return tester.delete()
                .uri("/api/resources/" + id)
                .exchange();
    }

    private MvcTestResult testPut(String requestBody, Long id) {
        return tester.put()
                .uri("/api/resources/" + id)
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

    private Resource resource(boolean active) {
        Resource resource = new Resource();
        resource.setTimezone("UTC");
        resource.setName("Conference Room");
        resource.setType(ResourceType.DESK);
        resource.setHourlyPrice(BigDecimal.valueOf(100.00));
        resource.setOpenTime(LocalTime.parse("10:00"));
        resource.setCloseTime(LocalTime.parse("15:00"));
        resource.setActive(active);
        return resource;
    }

    private void assertMatches(ResourceResponse response, Resource entity) {
        assertThat(response.id()).isEqualTo(entity.getId());
        assertThat(response.name()).isEqualTo(entity.getName());
        assertThat(response.hourlyPrice()).isEqualByComparingTo(entity.getHourlyPrice());
        assertThat(response.openTime()).isEqualTo(entity.getOpenTime());
        assertThat(response.type()).isEqualTo(entity.getType());
        assertThat(response.closeTime()).isEqualTo(entity.getCloseTime());
        assertThat(response.timezone()).isEqualTo(entity.getTimezone());
    }

    private void assertUnchanged(Resource saved) {
        Resource resource = repository.findById(saved.getId()).orElseThrow();
        assertThat(resource.getId()).isEqualTo(saved.getId());
        assertThat(resource.getName()).isEqualTo(saved.getName());
        assertThat(resource.getHourlyPrice()).isEqualByComparingTo(saved.getHourlyPrice());
        assertThat(resource.getOpenTime()).isEqualTo(saved.getOpenTime());
        assertThat(resource.getType()).isEqualTo(saved.getType());
        assertThat(resource.getCloseTime()).isEqualTo(saved.getCloseTime());
        assertThat(resource.getTimezone()).isEqualTo(saved.getTimezone());
        assertThat(repository.findAll()).hasSize(1);

    }

    @Test
    void returns200ForValidResourceId() {
        // given
        Resource resource = repository.save(resource());
        // when
        MvcTestResult result = testGet(resource.getId());
        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        ResourceResponse response = assertThat(result)
                .bodyJson()
                .convertTo(ResourceResponse.class)
                .actual();
        assertMatches(response, resource);
    }

    @Test
    void returns201ForValidResource() {
        // given + when
        MvcTestResult result = testPost(bodyWith("Conference Room",
                ResourceType.DESK, BigDecimal.valueOf(100),
                "10:00", "15:00", "UTC"));
        // then
        assertThat(result).hasStatus(HttpStatus.CREATED);
        ResourceResponse response = assertThat(result)
                .bodyJson()
                .convertTo(ResourceResponse.class)
                .actual();
        assertThat(repository.findAll()).hasSize(1);
        Resource resource = repository.findAll().getFirst();
        assertThat(result).bodyJson()
                .extractingPath("$.timezone")
                .asString()
                .contains("UTC");
        assertThat(result).bodyJson()
                .extractingPath("$.openTime")
                .asString()
                .contains("10:00");
        assertThat(result).bodyJson()
                .extractingPath("$.closeTime")
                .asString()
                .contains("15:00");
        assertMatches(response, resource);
        String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
        assertThat(location).endsWith("/api/resources/" + resource.getId());

    }

    @Test
    void returns404WhenResourceDoesNotExist() {
        // given + when
        MvcTestResult result = testGet(WRONG_ID);
        // then
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains(WRONG_ID.toString());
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
        MvcTestResult result = testPost(body(wrongField, value));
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
            "openTime,        15:00,  Opening time must be before close time",
            "timezone,    EuropeUTC,  Provided wrong zone for resources: EuropeUTC",
            "timezone,        UTC+1,  Provided wrong zone for resources: UTC+1",
    })
    void returnsDetailsForInvalidField(String wrongField, String value, String expectedDetail) {
        // given + when
        MvcTestResult result = testPost(body(wrongField, value));
        // then
        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(expectedDetail);
    }


    @Test
    void returns200ForValidResourceUpdate() {
        // given + when
        Long id = repository.save(resource()).getId();
        MvcTestResult result = testPut(bodyWith("Ultra Tennis Court",
                ResourceType.TENNIS_COURT, BigDecimal.valueOf(170),
                "11:00", "19:00", "America/Argentina/ComodRivadavia"), id);
        // then
        assertThat(result).hasStatus(HttpStatus.OK);
        ResourceResponse response = assertThat(result)
                .bodyJson()
                .convertTo(ResourceResponse.class)
                .actual();
        assertThat(repository.findAll()).hasSize(1);
        Resource created = repository.findAll().getFirst();
        assertThat(response.id()).isEqualTo(created.getId());
        assertThat(response.name()).isEqualTo("Ultra Tennis Court");
        assertThat(response.type()).isEqualTo(ResourceType.TENNIS_COURT);
        assertThat(response.hourlyPrice()).isEqualByComparingTo(String.valueOf(170));
        assertThat(response.openTime()).isEqualTo("11:00");
        assertThat(response.closeTime()).isEqualTo("19:00");
        assertThat(response.timezone()).isEqualTo("America/Argentina/ComodRivadavia");

    }

    @Test
    void returns404WhenResourceUpdateDoesNotExist() {
        // given + when
        Resource saved = repository.save(resource());
        MvcTestResult result = testPut(bodyWith("Ultra Tennis Court",
                ResourceType.TENNIS_COURT, BigDecimal.valueOf(170),
                "11:00", "19:00", "America/Argentina/ComodRivadavia"), WRONG_ID);
        // then
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(WRONG_ID.toString());
        assertThat(repository.findAll()).hasSize(1);
        assertUnchanged(saved);


    }

    @Test
    void returns404WhenGetDeletedResource() {
        // given + when
        Resource saved = repository.save(resource(false));
        System.out.println(saved.getId());
        Long id = saved.getId();
        MvcTestResult result = testGet(id);
        // then
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains(String.valueOf(id));
        assertThat(repository.findAll()).hasSize(1);
    }

    @Test
    void returns404WhenRemoveDeletedResource() {
        // given + when
        Resource saved = repository.save(resource(false));
        Long id = saved.getId();
        MvcTestResult result = testDelete(id);
        // then
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND);
        assertThat(result).bodyJson().extractingPath("$.detail")
                .asString().contains(id.toString());
        assertThat(repository.findAll()).hasSize(1);
    }

    @Test
    void returns404WhenUpdateDeletedResource() {
        // given + when
        Resource saved = repository.save(resource(false));
        MvcTestResult result = testPut(bodyWith("Ultra Tennis Court",
                ResourceType.TENNIS_COURT, BigDecimal.valueOf(170),
                "11:00", "19:00", "America/Argentina/ComodRivadavia"), WRONG_ID);
        // then
        assertThat(result).hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(WRONG_ID.toString());
        assertThat(repository.findAll()).hasSize(1);
        assertUnchanged(saved);


    }

    @ParameterizedTest(name = "wrongField={0}, value={1}, expectedField={2}")
    @MethodSource("invalidFields")
    void returnsValidationErrorForInvalidFieldUpdate(String wrongField, Object value, String expectedField) {
        // given + when
        Resource saved = repository.save(resource());
        MvcTestResult result = testPut(body(wrongField, value), saved.getId());
        // then
        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.errors")
                .asInstanceOf(InstanceOfAssertFactories.MAP)
                .containsOnlyKeys(expectedField);
        assertThat(repository.findAll()).hasSize(1);
        assertUnchanged(saved);
    }

    @ParameterizedTest(name = "wrongField={0}, value={1}, expectedDetail={2}")
    @CsvSource(value = {
            "openTime,        17:00,  Opening time must be before close time",
            "openTime,        15:00,  Opening time must be before close time",
            "timezone,    EuropeUTC,  Provided wrong zone for resources: EuropeUTC",
            "timezone,        UTC+1,  Provided wrong zone for resources: UTC+1",
    })
    void returnsDetailsForInvalidFieldUpdate(String wrongField, String value, String expectedDetail) {
        // given + when
        Resource saved = repository.save(resource());
        MvcTestResult result = testPut(body(wrongField, value), saved.getId());
        // then
        assertThat(result)
                .hasStatus(HttpStatus.BAD_REQUEST)
                .bodyJson()
                .extractingPath("$.detail")
                .asString().contains(expectedDetail);
    }

    @Test
    void returns204ForDelete() {
        // given + when
        Resource saved = repository.save(resource());
        MvcTestResult result = testDelete(saved.getId());
        // then
        assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
        assertThat(repository.findAll()).hasSize(1);
        Resource created = repository.findAll().getFirst();
        assertThat(created.isActive()).isFalse();
    }

    @Test
    void returns404ForDeleteNotExisting() {
        // given + when
        MvcTestResult result = testDelete(WRONG_ID);
        // then
        assertThat(result)
                .hasStatus(HttpStatus.NOT_FOUND)
                .bodyJson()
                .extractingPath("$.detail")
                .asString()
                .contains(WRONG_ID.toString());
        assertThat(repository.findAll()).isEmpty();
    }
}
