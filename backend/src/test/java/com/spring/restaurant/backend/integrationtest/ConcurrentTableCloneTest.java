package com.spring.restaurant.backend.integrationtest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.entity.Point;
import com.spring.restaurant.backend.entity.RestaurantTable;
import com.spring.restaurant.backend.repository.ReservationRepository;
import com.spring.restaurant.backend.repository.RestaurantTableRepository;
import com.spring.restaurant.backend.security.JwtTokenizer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class ConcurrentTableCloneTest implements TestData {

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtTokenizer jwtTokenizer;
    @Autowired private SecurityProperties securityProperties;
    @Autowired private RestaurantTableRepository tableRepository;
    @Autowired private ReservationRepository reservationRepository;
    @Autowired private DataSource dataSource;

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
        tableRepository.deleteAll();
    }

    private RestaurantTable createSource(long number) {
        RestaurantTable source = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(number)
            .withSeatCount(4)
            .withPosDescription("Source")
            .withActive(true)
            .build();
        source.setCenterCoordinates(new Point(7.5, 9.5));
        return tableRepository.saveAndFlush(source);
    }

    /**
     * A PostgreSQL SHARE table lock permits concurrent SELECTs but temporarily
     * blocks INSERTs. Before the cloning correction, several requests therefore
     * all observe the same free table number. With the correction, allocation
     * waits for the gate and then runs serially.
     */
    private List<MvcResult> cloneConcurrently(List<Long> sourceIds) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(sourceIds.size());
        CountDownLatch ready = new CountDownLatch(sourceIds.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<MvcResult>> futures = new ArrayList<>();
        try {
            try (Connection gate = dataSource.getConnection()) {
                gate.setAutoCommit(false);
                try (Statement statement = gate.createStatement()) {
                    statement.execute("LOCK TABLE restaurant_table IN SHARE MODE");
                }

                for (Long sourceId : sourceIds) {
                    futures.add(pool.submit(() -> {
                        ready.countDown();
                        if (!start.await(10, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Concurrent clone start was not released");
                        }
                        return mockMvc.perform(post("/api/v1/tables/clone/" + sourceId)
                                .header(securityProperties.getAuthHeader(),
                                    jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
                            .andReturn();
                    }));
                }

                assertTrue(ready.await(10, TimeUnit.SECONDS));
                start.countDown();
                // Give requests time to reach the blocked write before opening the gate.
                Thread.sleep(750);
                gate.commit();
            }

            List<MvcResult> responses = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                responses.add(future.get(45, TimeUnit.SECONDS));
            }
            return responses;
        } finally {
            start.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void parallelClonesOfSameSourceReceiveDistinctSequentialNumbers() throws Exception {
        RestaurantTable source = createSource(8844001L);
        List<Long> requests = java.util.Collections.nCopies(6, source.getId());

        List<MvcResult> responses = cloneConcurrently(requests);

        Set<Long> numbers = new HashSet<>();
        Set<Long> coordinateIds = new HashSet<>();
        for (MvcResult response : responses) {
            assertEquals(200, response.getResponse().getStatus(),
                response.getResponse().getContentAsString());
            JsonNode cloned = objectMapper.readTree(response.getResponse().getContentAsString());
            numbers.add(cloned.get("tableNum").asLong());
            assertNotEquals(source.getId(), cloned.get("id").asLong());
            JsonNode coordinates = cloned.get("centerCoordinates");
            assertNotNull(coordinates);
            coordinateIds.add(coordinates.get("id").asLong());
            assertNotEquals(source.getCenterCoordinates().getId(), coordinates.get("id").asLong());
            assertEquals(7.5, coordinates.get("x").asDouble());
            assertEquals(9.5, coordinates.get("y").asDouble());
        }

        assertEquals(Set.of(8844002L, 8844003L, 8844004L,
            8844005L, 8844006L, 8844007L), numbers);
        assertEquals(6, coordinateIds.size());
        assertEquals(7L, tableRepository.count());
        assertEquals(8844001L, tableRepository.findById(source.getId()).orElseThrow().getTableNum());
    }

    @Test
    void clonesFromDifferentSourcesCannotAllocateTheSameFreeNumber() throws Exception {
        RestaurantTable first = createSource(8844101L);
        RestaurantTable second = createSource(8844102L);

        List<MvcResult> responses = cloneConcurrently(List.of(first.getId(), second.getId()));

        Set<Long> numbers = new HashSet<>();
        for (MvcResult response : responses) {
            assertEquals(200, response.getResponse().getStatus(),
                response.getResponse().getContentAsString());
            numbers.add(objectMapper.readTree(response.getResponse().getContentAsString())
                .get("tableNum").asLong());
        }

        assertEquals(Set.of(8844103L, 8844104L), numbers);
        assertEquals(4L, tableRepository.count());
        assertEquals(8844101L, tableRepository.findById(first.getId()).orElseThrow().getTableNum());
        assertEquals(8844102L, tableRepository.findById(second.getId()).orElseThrow().getTableNum());
    }
}
