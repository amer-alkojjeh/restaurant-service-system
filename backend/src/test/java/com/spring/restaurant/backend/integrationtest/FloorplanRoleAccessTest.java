package com.spring.restaurant.backend.integrationtest;

import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.entity.FloorLayout;
import com.spring.restaurant.backend.entity.RestaurantTable;
import com.spring.restaurant.backend.repository.FloorLayoutRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class FloorplanRoleAccessTest implements TestData {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtTokenizer jwtTokenizer;
    @Autowired private SecurityProperties securityProperties;
    @Autowired private RestaurantTableRepository tableRepository;
    @Autowired private ReservationRepository reservationRepository;
    @Autowired private FloorLayoutRepository layoutRepository;

    @BeforeEach
    void resetFloorplanFixtures() {
        reservationRepository.deleteAll();
        tableRepository.deleteAll();
        layoutRepository.deleteAll();
    }

    private String adminToken() {
        return jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES);
    }

    private String waiterToken() {
        return jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES);
    }

    private MockHttpServletRequestBuilder asWaiter(MockHttpServletRequestBuilder request) {
        return request.header(securityProperties.getAuthHeader(), waiterToken());
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(securityProperties.getAuthHeader(), adminToken());
    }

    private RestaurantTable createActiveTable() {
        RestaurantTable table = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(991L)
            .withPosDescription("Role verification table")
            .withSeatCount(4)
            .withActive(true)
            .build();
        return tableRepository.saveAndFlush(table);
    }

    @Test
    void waiterCanReadTableListAndDetailsRequiredByFloorplan() throws Exception {
        RestaurantTable table = createActiveTable();

        mockMvc.perform(asWaiter(get(TABLE_BASE_URI + "/")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(table.getId()));

        mockMvc.perform(asWaiter(get(TABLE_BASE_URI + "/" + table.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tableNum").value(991));
    }

    @Test
    void waiterCanRequestTableSuggestionForReservationForm() throws Exception {
        createActiveTable();

        mockMvc.perform(asWaiter(get(TABLE_BASE_URI)
                .param("numberOfGuests", "2")
                .param("idOfReservationToIgnore", "")
                .param("startDateTime", "2099-05-01T12:00:00")
                .param("endDateTime", "2099-05-01T14:00:00")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].tableNum").value(991));
    }

    @Test
    void waiterCanReadSavedLayoutRequiredByReservationForm() throws Exception {
        FloorLayout layout = layoutRepository.saveAndFlush(
            FloorLayout.FloorLayoutBuilder.aLayout()
                .withSerializedLayout("{\"objects\":[]}")
                .buildFloorLayout());

        mockMvc.perform(asWaiter(get(FLOOR_LAYOUT_BASE_URI + "/" + layout.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.serializedLayout").value("{\"objects\":[]}"));
    }

    @Test
    void waiterCannotModifyPersistedFloorLayout() throws Exception {
        FloorLayout layout = layoutRepository.saveAndFlush(
            FloorLayout.FloorLayoutBuilder.aLayout()
                .withSerializedLayout("original")
                .buildFloorLayout());
        String change = "{\"id\":" + layout.getId() + ",\"serializedLayout\":\"tampered\"}";

        mockMvc.perform(asWaiter(patch(FLOOR_LAYOUT_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON).content(change)))
            .andExpect(status().isForbidden());

        assertEquals("original", layoutRepository.findById(layout.getId()).orElseThrow().getSerializedLayout());
    }

    @Test
    void administratorCanStillUpdateSavedLayout() throws Exception {
        FloorLayout layout = layoutRepository.saveAndFlush(
            FloorLayout.FloorLayoutBuilder.aLayout()
                .withSerializedLayout("original")
                .buildFloorLayout());
        String change = "{\"id\":" + layout.getId() + ",\"serializedLayout\":\"updated\"}";

        mockMvc.perform(asAdmin(patch(FLOOR_LAYOUT_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON).content(change)))
            .andExpect(status().isOk());

        assertEquals("updated", layoutRepository.findById(layout.getId()).orElseThrow().getSerializedLayout());
    }

    @Test
    void waiterMayChangeTableAvailabilityWithoutChangingTableDetails() throws Exception {
        RestaurantTable table = createActiveTable();

        mockMvc.perform(asWaiter(patch(TABLE_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"id\":" + table.getId() + ",\"active\":false}")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.active").value(false));

        RestaurantTable persisted = tableRepository.findById(table.getId()).orElseThrow();
        assertEquals(991L, persisted.getTableNum());
        assertEquals(4, persisted.getSeatCount());
        assertTrue(!persisted.getActive());
    }

    @Test
    void waiterCannotCreateEditCloneDeleteOrMoveRestaurantTables() throws Exception {
        RestaurantTable table = createActiveTable();
        String full = "{\"id\":" + table.getId() + ",\"tableNum\":991,\"seatCount\":4,\"active\":true}";
        String coordinates = "{\"id\":" + table.getId() + ",\"centerCoordinates\":{\"x\":4,\"y\":7}}";

        MockHttpServletRequestBuilder[] forbidden = {
            post(TABLE_BASE_URI).contentType(MediaType.APPLICATION_JSON).content(full),
            put(TABLE_BASE_URI).contentType(MediaType.APPLICATION_JSON).content(full),
            post(TABLE_BASE_URI + "/clone/" + table.getId()),
            delete(TABLE_BASE_URI + "/" + table.getId()),
            patch(TABLE_BASE_URI + "/coordinates").contentType(MediaType.APPLICATION_JSON).content(coordinates)
        };
        for (MockHttpServletRequestBuilder request : forbidden) {
            mockMvc.perform(asWaiter(request)).andExpect(status().isForbidden());
        }

        assertEquals(1, tableRepository.count());
        assertEquals(991L, tableRepository.findById(table.getId()).orElseThrow().getTableNum());
    }

    @Test
    void waiterCannotCreateSavedFloorLayout() throws Exception {
        mockMvc.perform(asWaiter(post(FLOOR_LAYOUT_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"serializedLayout\":\"new layout\"}")))
            .andExpect(status().isForbidden());
        assertEquals(0, layoutRepository.count());
    }

    @Test
    void anonymousClientsCannotReadFloorplanOrChangeAvailability() throws Exception {
        RestaurantTable table = createActiveTable();
        FloorLayout layout = layoutRepository.saveAndFlush(
            FloorLayout.FloorLayoutBuilder.aLayout()
                .withSerializedLayout("original")
                .buildFloorLayout());

        mockMvc.perform(get(TABLE_BASE_URI)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(TABLE_BASE_URI + "/" + table.getId()))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(get(FLOOR_LAYOUT_BASE_URI + "/" + layout.getId()))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(patch(TABLE_BASE_URI).contentType(MediaType.APPLICATION_JSON)
            .content("{\"id\":" + table.getId() + ",\"active\":false}"))
            .andExpect(status().isUnauthorized());

        assertTrue(tableRepository.findById(table.getId()).orElseThrow().getActive());
        assertEquals("original", layoutRepository.findById(layout.getId()).orElseThrow().getSerializedLayout());
    }
}
