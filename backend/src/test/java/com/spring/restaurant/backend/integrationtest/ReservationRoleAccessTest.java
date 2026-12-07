package com.spring.restaurant.backend.integrationtest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.endpoint.dto.ReservationDto;
import com.spring.restaurant.backend.entity.ApplicationUser;
import com.spring.restaurant.backend.entity.RestaurantTable;
import com.spring.restaurant.backend.repository.ReservationRepository;
import com.spring.restaurant.backend.repository.RestaurantTableRepository;
import com.spring.restaurant.backend.repository.UserRepository;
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

import java.time.LocalDateTime;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ReservationRoleAccessTest implements TestData {

    private static final String GUEST = "Reservation role test guest";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtTokenizer jwtTokenizer;
    @Autowired private SecurityProperties securityProperties;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RestaurantTableRepository tableRepository;
    @Autowired private ReservationRepository reservationRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void resetReservations() {
        reservationRepository.deleteAll();
        tableRepository.deleteAll();
    }

    private MockHttpServletRequestBuilder asWaiter(MockHttpServletRequestBuilder request) {
        return request.header(securityProperties.getAuthHeader(),
            jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES));
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(securityProperties.getAuthHeader(),
            jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES));
    }

    private RestaurantTable createTable() {
        return tableRepository.saveAndFlush(RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(9915L)
            .withSeatCount(4)
            .withActive(true)
            .withPosDescription("Reservation role access")
            .build());
    }

    private ReservationDto newReservation(RestaurantTable table) {
        ReservationDto dto = new ReservationDto();
        dto.setGuestName(GUEST);
        dto.setNumberOfGuests(2);
        dto.setContactInformation("test-contact");
        dto.setComment("Role access verification");
        dto.setStartDateTime(LocalDateTime.of(2099, 5, 1, 12, 0));
        dto.setEndDateTime(LocalDateTime.of(2099, 5, 1, 14, 0));
        dto.setRestaurantTables(Set.of(table));
        return dto;
    }

    private String reservationBody(ReservationDto reservation) throws Exception {
        return objectMapper.writeValueAsString(reservation);
    }

    private MvcResult createAsAdmin(ReservationDto reservation) throws Exception {
        return mockMvc.perform(asAdmin(post(RESERVATION_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .content(reservationBody(reservation))))
            .andExpect(status().isCreated())
            .andReturn();
    }

    @Test
    void waiterCanListAndFilterExistingReservations() throws Exception {
        RestaurantTable table = createTable();
        JsonNode created = objectMapper.readTree(createAsAdmin(newReservation(table))
            .getResponse().getContentAsString());
        long id = created.get("id").asLong();

        mockMvc.perform(asWaiter(get(RESERVATION_BASE_URI)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(id));

        mockMvc.perform(asWaiter(get(RESERVATION_BASE_URI)
                .param("startDateTime", "2099-05-01T11:00:00")
                .param("endDateTime", "2099-05-01T15:00:00")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(id));

        mockMvc.perform(asWaiter(get(FILTER_RESERVATIONS_BASE_URI)
                .param("guestName", GUEST)
                .param("startDateTime", "")
                .param("endDateTime", "")
                .param("tableNum", "")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void waiterCanFilterWithoutOptionalCriteria() throws Exception {
        RestaurantTable table = createTable();
        long id = objectMapper.readTree(createAsAdmin(newReservation(table))
            .getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(asWaiter(get(FILTER_RESERVATIONS_BASE_URI)
                .param("guestName", "")
                .param("startDateTime", "")
                .param("endDateTime", "")
                .param("tableNum", "")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void waiterCanFilterWithOnlyDateOrTableCriteria() throws Exception {
        RestaurantTable table = createTable();
        long id = objectMapper.readTree(createAsAdmin(newReservation(table))
            .getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(asWaiter(get(FILTER_RESERVATIONS_BASE_URI)
                .param("guestName", "")
                .param("startDateTime", "2099-05-01T11:00:00")
                .param("endDateTime", "")
                .param("tableNum", "")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(id));

        mockMvc.perform(asWaiter(get(FILTER_RESERVATIONS_BASE_URI)
                .param("guestName", "")
                .param("startDateTime", "")
                .param("endDateTime", "2099-05-01T15:00:00")
                .param("tableNum", "")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(id));

        mockMvc.perform(asWaiter(get(FILTER_RESERVATIONS_BASE_URI)
                .param("guestName", "")
                .param("startDateTime", "")
                .param("endDateTime", "")
                .param("tableNum", "9915")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(id));
    }

    @Test
    void waiterCanReadReservationDetails() throws Exception {
        RestaurantTable table = createTable();
        long id = objectMapper.readTree(createAsAdmin(newReservation(table))
            .getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(asWaiter(get(RESERVATION_BASE_URI + "/" + id)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.guestName").value(GUEST));
    }

    @Test
    void waiterCanCreateReservationAndPersistIt() throws Exception {
        RestaurantTable table = createTable();
        MvcResult result = mockMvc.perform(asWaiter(post(RESERVATION_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .content(reservationBody(newReservation(table)))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.guestName").value(GUEST))
            .andReturn();

        long id = objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(1L, reservationRepository.count());
        assertEquals(GUEST, reservationRepository.findById(id).orElseThrow().getGuestName());
    }

    @Test
    void waiterCanEditReservationWithoutChangingItsIdentity() throws Exception {
        RestaurantTable table = createTable();
        MvcResult created = createAsAdmin(newReservation(table));
        ReservationDto updated = objectMapper.readValue(
            created.getResponse().getContentAsString(), ReservationDto.class);
        long id = updated.getId();
        updated.setGuestName("Updated by waiter");

        mockMvc.perform(asWaiter(put(RESERVATION_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .content(reservationBody(updated))))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(id))
            .andExpect(jsonPath("$.guestName").value("Updated by waiter"));

        assertEquals(1L, reservationRepository.count());
        assertEquals("Updated by waiter",
            reservationRepository.findById(id).orElseThrow().getGuestName());
    }

    @Test
    void waiterCanDeleteReservationWithoutDeletingItsTable() throws Exception {
        RestaurantTable table = createTable();
        long id = objectMapper.readTree(createAsAdmin(newReservation(table))
            .getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(asWaiter(delete(RESERVATION_BASE_URI + "/" + id)))
            .andExpect(status().isOk());

        assertTrue(reservationRepository.findById(id).isEmpty());
        assertTrue(tableRepository.findById(table.getId()).isPresent());
    }

    @Test
    void anonymousClientsCannotReadOrMutateReservations() throws Exception {
        RestaurantTable table = createTable();
        MvcResult created = createAsAdmin(newReservation(table));
        ReservationDto dto = objectMapper.readValue(
            created.getResponse().getContentAsString(), ReservationDto.class);
        long id = dto.getId();

        MockHttpServletRequestBuilder[] requests = {
            get(RESERVATION_BASE_URI),
            get(RESERVATION_BASE_URI + "/" + id),
            get(RESERVATION_BASE_URI)
                .param("startDateTime", "2099-05-01T11:00:00")
                .param("endDateTime", "2099-05-01T15:00:00"),
            get(FILTER_RESERVATIONS_BASE_URI).param("guestName", GUEST),
            post(RESERVATION_BASE_URI).contentType(MediaType.APPLICATION_JSON)
                .content(reservationBody(newReservation(table))),
            put(RESERVATION_BASE_URI).contentType(MediaType.APPLICATION_JSON)
                .content(reservationBody(dto)),
            delete(RESERVATION_BASE_URI + "/" + id)
        };
        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request).andExpect(status().isUnauthorized());
        }

        assertEquals(1L, reservationRepository.count());
        assertEquals(GUEST, reservationRepository.findById(id).orElseThrow().getGuestName());
    }

    @Test
    void previouslyIssuedWaiterTokenCannotAccessReservationsAfterBlocking() throws Exception {
        String issuedToken = jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES);
        ApplicationUser waiter = userRepository.getUserByEmail(DEFAULT_USER);
        waiter.setBlocked(true);
        userRepository.saveAndFlush(waiter);

        mockMvc.perform(get(RESERVATION_BASE_URI)
                .header(securityProperties.getAuthHeader(), issuedToken))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post(RESERVATION_BASE_URI)
                .header(securityProperties.getAuthHeader(), issuedToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"))
            .andExpect(status().isUnauthorized());
        assertEquals(0L, reservationRepository.count());
    }
}
