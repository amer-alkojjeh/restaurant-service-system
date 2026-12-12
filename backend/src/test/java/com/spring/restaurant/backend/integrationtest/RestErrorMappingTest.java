package com.spring.restaurant.backend.integrationtest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.entity.Category;
import com.spring.restaurant.backend.entity.Dish;
import com.spring.restaurant.backend.entity.RestaurantTable;
import com.spring.restaurant.backend.repository.DishRepository;
import com.spring.restaurant.backend.repository.ReservationRepository;
import com.spring.restaurant.backend.repository.RestaurantTableRepository;
import com.spring.restaurant.backend.security.JwtTokenizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class RestErrorMappingTest implements TestData {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtTokenizer jwtTokenizer;
    @Autowired private SecurityProperties securityProperties;
    @Autowired private RestaurantTableRepository tableRepository;
    @Autowired private ReservationRepository reservationRepository;
    @Autowired private DishRepository dishRepository;

    @BeforeEach
    void cleanFixtures() {
        reservationRepository.deleteAll();
        tableRepository.deleteAll();
        dishRepository.deleteAll();
    }

    private MvcResult send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(securityProperties.getAuthHeader(),
            jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES))).andReturn();
    }

    private MvcResult jsonPost(String uri, Object body) throws Exception {
        return send(post(uri).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body)));
    }

    private MvcResult jsonPut(String uri, Object body) throws Exception {
        return send(put(uri).contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body)));
    }

    private RestaurantTable saveTable(long number, int seats) {
        RestaurantTable table = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(number).withSeatCount(seats).withActive(true).build();
        return tableRepository.saveAndFlush(table);
    }

    private Map<String, Object> tableBody(long number, int seats) {
        return Map.of("tableNum", number, "seatCount", seats, "active", true);
    }

    @Test
    void beanValidationErrorReturnsJsonWithFieldDetails() throws Exception {
        MvcResult result = jsonPost("/api/v1/tables", tableBody(9890101L, 0));

        assertEquals(400, result.getResponse().getStatus());
        assertTrue(MediaType.APPLICATION_JSON.isCompatibleWith(
            MediaType.parseMediaType(result.getResponse().getContentType())));
        JsonNode error = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(error.hasNonNull("message"));
        assertTrue(error.has("validationErrors"));
        assertTrue(error.get("validationErrors").isArray());
        assertTrue(error.get("validationErrors").toString().contains("seatCount"));
        assertEquals(0L, tableRepository.count());
    }

    @Test
    void creatingDuplicateTableNumberReturnsConflictWithoutExposingDatabaseDetails() throws Exception {
        RestaurantTable original = saveTable(9890201L, 4);

        MvcResult result = jsonPost("/api/v1/tables", tableBody(9890201L, 8));

        assertEquals(409, result.getResponse().getStatus());
        assertTrue(MediaType.APPLICATION_JSON.isCompatibleWith(
            MediaType.parseMediaType(result.getResponse().getContentType())));
        JsonNode error = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(error.hasNonNull("message"));
        String responseText = result.getResponse().getContentAsString().toLowerCase();
        assertTrue(!responseText.contains("constraint") && !responseText.contains("sql"));
        assertEquals(1L, tableRepository.count());
        assertEquals(4, tableRepository.findById(original.getId()).orElseThrow().getSeatCount());
    }

    @Test
    void updatingToAnOccupiedTableNumberReturnsConflictAndPreservesBothRows() throws Exception {
        RestaurantTable first = saveTable(9890301L, 2);
        RestaurantTable second = saveTable(9890302L, 4);

        MvcResult result = jsonPut("/api/v1/tables",
            Map.of("id", second.getId(), "tableNum", first.getTableNum(),
                "seatCount", 10, "active", true));

        assertEquals(409, result.getResponse().getStatus());
        assertEquals(2L, tableRepository.count());
        assertEquals(9890301L, tableRepository.findById(first.getId()).orElseThrow().getTableNum());
        RestaurantTable unchanged = tableRepository.findById(second.getId()).orElseThrow();
        assertEquals(9890302L, unchanged.getTableNum());
        assertEquals(4, unchanged.getSeatCount());
    }

    @Test
    void updatingDishWithoutIdIsBadRequestInsteadOfServerError() throws Exception {
        MvcResult result = jsonPut("/api/v1/dishes",
            Map.of("name", "missing ID", "price", 150, "category", "FOOD"));

        assertEquals(400, result.getResponse().getStatus());
        assertEquals(0L, dishRepository.count());
    }

    @Test
    void missingDishErrorIdentifiesTheRequestedId() throws Exception {
        MvcResult result = send(get("/api/v1/dishes/9890999"));

        assertEquals(404, result.getResponse().getStatus());
        assertTrue(result.getResponse().getContentAsString().contains("9890999"));
    }
    @Test
    void updatingTableWithoutIdReturnsBadRequest() throws Exception {
        MvcResult result = jsonPut("/api/v1/tables", tableBody(9890401L, 3));
        assertEquals(400, result.getResponse().getStatus());
        assertEquals(0L, tableRepository.count());
    }

    @Test
    void changingTableStatusWithoutIdReturnsBadRequest() throws Exception {
        MvcResult result = send(patch("/api/v1/tables")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("active", true))));
        assertEquals(400, result.getResponse().getStatus());
        assertEquals(0L, tableRepository.count());
    }

    @Test
    void changingTableCoordinatesWithoutIdReturnsBadRequest() throws Exception {
        MvcResult result = send(patch("/api/v1/tables/coordinates")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(
                Map.of("centerCoordinates", Map.of("x", 1.0, "y", 2.0)))));
        assertEquals(400, result.getResponse().getStatus());
        assertEquals(0L, tableRepository.count());
    }

    @Test
    void updatingFloorLayoutWithoutIdReturnsBadRequest() throws Exception {
        MvcResult result = send(patch("/api/v1/layout")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(Map.of("serializedLayout", "updated"))));
        assertEquals(400, result.getResponse().getStatus());
    }

    @Test
    void updatingReservationWithoutIdReturnsBadRequest() throws Exception {
        MvcResult result = jsonPut("/api/v1/reservations",
            Map.of("guestName", "Missing reservation ID"));
        assertEquals(400, result.getResponse().getStatus());
    }

}
