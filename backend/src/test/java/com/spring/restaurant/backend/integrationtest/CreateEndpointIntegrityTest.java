package com.spring.restaurant.backend.integrationtest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.entity.Category;
import com.spring.restaurant.backend.entity.Dish;
import com.spring.restaurant.backend.entity.FloorLayout;
import com.spring.restaurant.backend.entity.Point;
import com.spring.restaurant.backend.entity.RestaurantTable;
import com.spring.restaurant.backend.entity.Reservation;
import com.spring.restaurant.backend.repository.DishRepository;
import com.spring.restaurant.backend.repository.FloorLayoutRepository;
import com.spring.restaurant.backend.repository.RestaurantTableRepository;
import com.spring.restaurant.backend.repository.ReservationRepository;
import com.spring.restaurant.backend.security.JwtTokenizer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class CreateEndpointIntegrityTest implements TestData {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtTokenizer jwtTokenizer;
    @Autowired private SecurityProperties securityProperties;
    @Autowired private DishRepository dishRepository;
    @Autowired private RestaurantTableRepository tableRepository;
    @Autowired private FloorLayoutRepository layoutRepository;
    @Autowired private ReservationRepository reservationRepository;

    @BeforeEach
    void beforeEach() {
        clearFixtures();
    }

    @AfterEach
    void afterEach() {
        clearFixtures();
    }

    private void clearFixtures() {
        reservationRepository.deleteAll();
        layoutRepository.deleteAll();
        tableRepository.deleteAll();
        dishRepository.deleteAll();
    }

    private MvcResult adminPost(String endpoint, Object dto) throws Exception {
        return mockMvc.perform(post(endpoint)
                .header(securityProperties.getAuthHeader(),
                    jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dto)))
            .andReturn();
    }

    @Test
    void dishCreationWithExistingRowIdMustNotOverwriteDish() throws Exception {
        Dish original = new Dish();
        original.setName("Original menu dish");
        original.setPrice(1500L);
        original.setCategory(Category.FOOD);
        original = dishRepository.saveAndFlush(original);

        Dish proposed = new Dish();
        proposed.setId(original.getId());
        proposed.setName("New menu dish");
        proposed.setPrice(2500L);
        proposed.setCategory(Category.DRINK);

        MvcResult response = adminPost("/api/v1/dishes", proposed);
        assertEquals(201, response.getResponse().getStatus());

        JsonNode created = objectMapper.readTree(response.getResponse().getContentAsString());
        assertNotEquals(original.getId(), created.get("id").asLong());
        Dish preserved = dishRepository.findById(original.getId()).orElseThrow();
        assertEquals("Original menu dish", preserved.getName());
        assertEquals(1500L, preserved.getPrice());
        assertEquals(Category.FOOD, preserved.getCategory());
        assertEquals(2L, dishRepository.count());
    }

    @Test
    void tableCreationWithExistingRowIdMustNotOverwriteTable() throws Exception {
        RestaurantTable original = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(99111L).withSeatCount(2)
            .withPosDescription("Original table").withActive(true).build();
        original = tableRepository.saveAndFlush(original);

        RestaurantTable proposed = RestaurantTable.RestaurantTableBuilder.aTable()
            .withId(original.getId()).withTableNum(99112L).withSeatCount(8)
            .withPosDescription("New table").withActive(false).build();

        MvcResult response = adminPost("/api/v1/tables", proposed);
        assertEquals(200, response.getResponse().getStatus());

        JsonNode created = objectMapper.readTree(response.getResponse().getContentAsString());
        assertNotEquals(original.getId(), created.get("id").asLong());
        RestaurantTable preserved = tableRepository.findById(original.getId()).orElseThrow();
        assertEquals(99111L, preserved.getTableNum());
        assertEquals(2, preserved.getSeatCount());
        assertTrue(preserved.getActive());
        assertEquals(2L, tableRepository.count());
    }


    @Test
    void tableCreationWithExistingNestedCoordinateIdCreatesIndependentPoint() throws Exception {
        RestaurantTable source = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(99131L).withSeatCount(2).withActive(true).build();
        source.setCenterCoordinates(new Point(5.0, 6.0));
        source = tableRepository.saveAndFlush(source);
        Long sourceId = source.getId();
        Long originalPointId = source.getCenterCoordinates().getId();
        assertNotNull(originalPointId);

        String body = objectMapper.writeValueAsString(Map.of(
            "tableNum", 99132,
            "seatCount", 4,
            "active", true,
            "centerCoordinates", Map.of(
                "id", originalPointId,
                "x", 20.0,
                "y", 30.0
            )
        ));

        MvcResult response = mockMvc.perform(post("/api/v1/tables")
                .header(securityProperties.getAuthHeader(),
                    jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andReturn();
        assertEquals(200, response.getResponse().getStatus());

        JsonNode created = objectMapper.readTree(response.getResponse().getContentAsString());
        assertNotEquals(sourceId, created.get("id").asLong());
        assertNotEquals(originalPointId, created.get("centerCoordinates").get("id").asLong());
        RestaurantTable preserved = tableRepository.findById(sourceId).orElseThrow();
        assertEquals(originalPointId, preserved.getCenterCoordinates().getId());
        assertEquals(5.0, preserved.getCenterCoordinates().getX());
        assertEquals(6.0, preserved.getCenterCoordinates().getY());
        assertEquals(2L, tableRepository.count());
    }

    @Test
    void reservationCreationWithExistingRowIdMustNotOverwriteBooking() throws Exception {
        RestaurantTable originalTable = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(99121L).withSeatCount(4).withActive(true).build();
        RestaurantTable alternativeTable = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(99122L).withSeatCount(4).withActive(true).build();
        originalTable = tableRepository.saveAndFlush(originalTable);
        alternativeTable = tableRepository.saveAndFlush(alternativeTable);

        Reservation original = Reservation.ReservationBuilder.aReservation()
            .withGuestName("Original booking").withNumberOfGuests(2)
            .withStartDateTime(LocalDateTime.of(2099, 5, 1, 12, 0))
            .withEndDateTime(LocalDateTime.of(2099, 5, 1, 14, 0))
            .withTables(Set.of(originalTable)).build();
        original = reservationRepository.saveAndFlush(original);

        String body = objectMapper.writeValueAsString(Map.of(
            "id", original.getId(),
            "guestName", "New booking",
            "numberOfGuests", 3,
            "startDateTime", "2099-05-02T12:00:00",
            "endDateTime", "2099-05-02T14:00:00",
            "restaurantTables", List.of(Map.of("id", alternativeTable.getId()))
        ));

        MvcResult response = mockMvc.perform(post("/api/v1/reservations")
                .header(securityProperties.getAuthHeader(),
                    jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES))
                .contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn();
        assertEquals(201, response.getResponse().getStatus());

        JsonNode created = objectMapper.readTree(response.getResponse().getContentAsString());
        assertNotEquals(original.getId(), created.get("id").asLong());
        Reservation preserved = reservationRepository.findById(original.getId()).orElseThrow();
        assertEquals("Original booking", preserved.getGuestName());
        assertEquals(LocalDateTime.of(2099, 5, 1, 12, 0), preserved.getStartDateTime());
        Long originalTableId = originalTable.getId();
        assertTrue(preserved.getRestaurantTables().stream()
            .anyMatch(table -> table.getId().equals(originalTableId)));
        assertEquals(2L, reservationRepository.count());
    }

    @Test
    void layoutCreationWithExistingRowIdMustNotOverwriteSavedLayout() throws Exception {
        FloorLayout original = FloorLayout.FloorLayoutBuilder.aLayout()
            .withSerializedLayout("original layout").buildFloorLayout();
        original = layoutRepository.saveAndFlush(original);

        FloorLayout proposed = FloorLayout.FloorLayoutBuilder.aLayout()
            .withId(original.getId())
            .withSerializedLayout("new layout")
            .buildFloorLayout();

        MvcResult response = adminPost("/api/v1/layout", proposed);
        assertEquals(200, response.getResponse().getStatus());

        JsonNode created = objectMapper.readTree(response.getResponse().getContentAsString());
        assertNotEquals(original.getId(), created.get("id").asLong());
        assertEquals("original layout",
            layoutRepository.findById(original.getId()).orElseThrow().getSerializedLayout());
        assertEquals(2L, layoutRepository.count());
    }
}
