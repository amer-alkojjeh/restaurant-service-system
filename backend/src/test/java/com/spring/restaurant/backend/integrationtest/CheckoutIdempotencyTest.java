package com.spring.restaurant.backend.integrationtest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.endpoint.dto.BillDto;
import com.spring.restaurant.backend.endpoint.dto.DishDto;
import com.spring.restaurant.backend.entity.Category;
import com.spring.restaurant.backend.entity.Dish;
import com.spring.restaurant.backend.repository.BillRepository;
import com.spring.restaurant.backend.repository.DishRepository;
import com.spring.restaurant.backend.repository.PurchaseRepository;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class CheckoutIdempotencyTest implements TestData {

    private static final String CHECKOUT_URL = "/api/v1/bills";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtTokenizer jwtTokenizer;
    @Autowired private SecurityProperties securityProperties;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private BillRepository billRepository;
    @Autowired private PurchaseRepository purchaseRepository;
    @Autowired private DishRepository dishRepository;

    @BeforeEach
    void reset() {
        clear();
    }

    @AfterEach
    void clear() {
        purchaseRepository.deleteAll();
        billRepository.deleteAll();
        dishRepository.deleteAll();
    }

    private Dish saveDish(String name) {
        Dish dish = new Dish();
        dish.setName(name);
        dish.setPrice(1250L);
        dish.setCategory(Category.FOOD);
        return dishRepository.saveAndFlush(dish);
    }

    private String billJson(List<Dish> dishes) throws Exception {
        List<DishDto> items = new ArrayList<>();
        for (Dish dish : dishes) {
            DishDto dto = new DishDto();
            dto.setId(dish.getId());
            dto.setName(dish.getName());
            dto.setPrice(dish.getPrice());
            dto.setCategory(dish.getCategory().name());
            items.add(dto);
        }
        BillDto bill = new BillDto();
        bill.setPaidAt(LocalDateTime.of(2099, 5, 1, 12, 0));
        bill.setDishes(items);
        bill.setServedTables("5");
        return objectMapper.writeValueAsString(bill);
    }

    private MvcResult send(String key, String body) throws Exception {
        return sendWithIdentity(key, body, ADMIN_USER, ADMIN_ROLES);
    }

    private MvcResult sendWithIdentity(String key, String body, String identity,
                                       List<String> roles) throws Exception {
        MockHttpServletRequestBuilder request = post(CHECKOUT_URL)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(identity, roles));
        if (key != null) {
            request.header("Idempotency-Key", key);
        }
        return mockMvc.perform(request).andReturn();
    }

    private JsonNode purchases(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    @Test
    void sameKeyAndSameRequestReturnOriginalInvoiceAndPurchaseOnRetry() throws Exception {
        Dish dish = saveDish("Idempotent soup");
        String body = billJson(List.of(dish, dish));
        String key = UUID.randomUUID().toString();

        MvcResult first = send(key, body);
        MvcResult second = send(key, body);

        assertEquals(200, first.getResponse().getStatus());
        assertEquals(200, second.getResponse().getStatus());
        assertEquals(purchases(first), purchases(second));
        assertEquals(1L, billRepository.count());
        assertEquals(2L, purchaseRepository.count());
    }

    @Test
    void sameKeyWithDifferentDishQuantitiesRejectsWithoutNewInvoice() throws Exception {
        Dish dish = saveDish("Idempotent soup");
        String key = UUID.randomUUID().toString();

        MvcResult first = send(key, billJson(List.of(dish)));
        MvcResult altered = send(key, billJson(List.of(dish, dish)));

        assertEquals(200, first.getResponse().getStatus());
        assertEquals(409, altered.getResponse().getStatus());
        assertEquals(1L, billRepository.count());
        assertEquals(1L, purchaseRepository.count());
    }

    @Test
    void distinctKeysPermitDistinctCheckoutsWithIdenticalContents() throws Exception {
        Dish dish = saveDish("Another order");
        String body = billJson(List.of(dish));

        MvcResult first = send(UUID.randomUUID().toString(), body);
        MvcResult second = send(UUID.randomUUID().toString(), body);

        assertEquals(200, first.getResponse().getStatus());
        assertEquals(200, second.getResponse().getStatus());
        assertNotEquals(purchases(first).get(0).get("invoiceId"),
            purchases(second).get(0).get("invoiceId"));
        assertEquals(2L, billRepository.count());
        assertEquals(2L, purchaseRepository.count());
    }

    @Test
    void malformedKeyIsRejectedBeforeCheckoutStarts() throws Exception {
        Dish dish = saveDish("Invalid key");

        MvcResult result = send("not-a-uuid", billJson(List.of(dish)));

        assertEquals(400, result.getResponse().getStatus());
        assertEquals(0L, billRepository.count());
        assertEquals(0L, purchaseRepository.count());
    }

    @Test
    void identicalKeyCannotBeReusedByDifferentAuthenticatedUser() throws Exception {
        Dish dish = saveDish("Bound to user");
        String key = UUID.randomUUID().toString();
        String body = billJson(List.of(dish));

        MvcResult first = send(key, body);
        MvcResult second = sendWithIdentity(key, body, DEFAULT_USER, USER_ROLES);

        assertEquals(200, first.getResponse().getStatus());
        assertEquals(409, second.getResponse().getStatus());
        assertEquals(1L, billRepository.count());
        assertEquals(1L, purchaseRepository.count());
    }

    @Test
    void failedCheckoutDoesNotReserveIdempotencyKey() throws Exception {
        Dish dish = saveDish("Retry after invalid order");
        String key = UUID.randomUUID().toString();
        BillDto invalid = new BillDto();
        invalid.setPaidAt(LocalDateTime.of(2099, 5, 1, 12, 0));

        MvcResult invalidResponse = send(key, objectMapper.writeValueAsString(invalid));
        MvcResult validResponse = send(key, billJson(List.of(dish)));

        assertEquals(422, invalidResponse.getResponse().getStatus());
        assertEquals(200, validResponse.getResponse().getStatus());
        assertEquals(1L, billRepository.count());
        assertEquals(1L, purchaseRepository.count());
    }

    @Test
    void repeatedRequestsInParallelCreateOnlyOneInvoice() throws Exception {
        Dish dish = saveDish("Parallel checkout");
        String key = UUID.randomUUID().toString();
        String body = billJson(List.of(dish, dish));
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<MvcResult> first = pool.submit(() -> {
                start.await();
                return send(key, body);
            });
            Future<MvcResult> second = pool.submit(() -> {
                start.await();
                return send(key, body);
            });
            start.countDown();
            MvcResult firstResult = first.get(30, TimeUnit.SECONDS);
            MvcResult secondResult = second.get(30, TimeUnit.SECONDS);

            assertEquals(200, firstResult.getResponse().getStatus());
            assertEquals(200, secondResult.getResponse().getStatus());
            assertEquals(purchases(firstResult), purchases(secondResult));
            assertEquals(1L, billRepository.count());
            assertEquals(2L, purchaseRepository.count());
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void noKeyContinuesToAllowLegacyCollectionCheckoutRequests() throws Exception {
        Dish dish = saveDish("Legacy collection checkout");
        String body = billJson(List.of(dish));

        MvcResult first = send(null, body);
        MvcResult second = send(null, body);

        assertEquals(200, first.getResponse().getStatus());
        assertEquals(200, second.getResponse().getStatus());
        assertEquals(2L, billRepository.count());
        assertEquals(2L, purchaseRepository.count());
    }
}
