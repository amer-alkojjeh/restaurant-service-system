package com.spring.restaurant.backend.integrationtest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.endpoint.dto.BillDto;
import com.spring.restaurant.backend.endpoint.dto.DishDto;
import com.spring.restaurant.backend.entity.ApplicationUser;
import com.spring.restaurant.backend.entity.Bill;
import com.spring.restaurant.backend.entity.Category;
import com.spring.restaurant.backend.entity.Dish;
import com.spring.restaurant.backend.repository.BillRepository;
import com.spring.restaurant.backend.repository.DishRepository;
import com.spring.restaurant.backend.repository.PurchaseRepository;
import com.spring.restaurant.backend.repository.UserRepository;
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
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class BillingRoleAccessTest implements TestData {

    private static final String BILLS = "/api/v1/bills";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtTokenizer jwtTokenizer;
    @Autowired private SecurityProperties securityProperties;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private BillRepository billRepository;
    @Autowired private PurchaseRepository purchaseRepository;
    @Autowired private DishRepository dishRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void resetBillingFixtures() {
        cleanBillingFixtures();
    }

    @AfterEach
    void cleanBillingFixtures() {
        purchaseRepository.deleteAll();
        billRepository.deleteAll();
        dishRepository.deleteAll();
    }

    private MockHttpServletRequestBuilder asWaiter(MockHttpServletRequestBuilder request) {
        return request.header(securityProperties.getAuthHeader(),
            jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES));
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(securityProperties.getAuthHeader(),
            jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES));
    }

    private Bill existingInvoice() {
        Bill bill = new Bill();
        bill.setInvoiceId(778899001L);
        bill.setPdf(new byte[]{1, 2, 3, 4});
        bill.setPaidAt(LocalDateTime.of(2099, 5, 1, 12, 0));
        bill.setTotalCost(12.50);
        bill.setServedTables("5");
        return billRepository.saveAndFlush(bill);
    }

    private String validCheckoutBody() throws Exception {
        Dish dish = new Dish();
        dish.setName("Waiter checkout dish");
        dish.setPrice(1250L);
        dish.setCategory(Category.FOOD);
        Dish saved = dishRepository.saveAndFlush(dish);

        DishDto dishDto = new DishDto();
        dishDto.setId(saved.getId());
        dishDto.setName(saved.getName());
        dishDto.setPrice(saved.getPrice());
        dishDto.setCategory(saved.getCategory().name());

        BillDto bill = new BillDto();
        bill.setPaidAt(LocalDateTime.now());
        bill.setDishes(List.of(dishDto));
        return objectMapper.writeValueAsString(bill);
    }

    @Test
    void waiterCanListInvoiceSummariesWithoutDownloadingPdfData() throws Exception {
        existingInvoice();

        mockMvc.perform(asWaiter(get(BILLS)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].invoiceId").value("778899001"))
            .andExpect(jsonPath("$[0].totalCost").value(12.50))
            .andExpect(jsonPath("$[0].pdf").doesNotExist());
    }

    @Test
    void waiterCanOpenInvoicePdfThroughExistingBillingPage() throws Exception {
        existingInvoice();

        mockMvc.perform(asWaiter(get(BILLS + "/778899001")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.invoiceId").value("778899001"))
            .andExpect(jsonPath("$.pdf").value("AQIDBA=="));
    }

    @Test
    void waiterCanCompleteCheckoutWithServerAllocatedInvoice() throws Exception {
        String body = validCheckoutBody();

        MvcResult result = mockMvc.perform(asWaiter(post(BILLS)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)))
            .andExpect(status().isOk())
            .andReturn();

        JsonNode purchases = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(purchases.isArray());
        assertEquals(1, purchases.size());
        String invoice = purchases.get(0).get("invoiceId").asText();
        assertNotNull(billRepository.findByInvoiceId(Long.parseLong(invoice)));
        assertEquals(1L, purchaseRepository.count());
        assertEquals(1L, billRepository.count());
    }

    @Test
    void waiterCannotUseLegacyClientAssignedInvoiceRoute() throws Exception {
        String body = validCheckoutBody();

        mockMvc.perform(asWaiter(post(BILLS + "/778899001")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)))
            .andExpect(status().isForbidden());

        assertEquals(0L, purchaseRepository.count());
        assertEquals(0L, billRepository.count());
    }

    @Test
    void administratorStillCanReadAndDownloadInvoices() throws Exception {
        existingInvoice();

        mockMvc.perform(asAdmin(get(BILLS)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].invoiceId").value("778899001"));

        mockMvc.perform(asAdmin(get(BILLS + "/778899001")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.pdf").value("AQIDBA=="));
    }

    @Test
    void anonymousClientsCannotReadInvoicesOrCreateCheckouts() throws Exception {
        existingInvoice();

        mockMvc.perform(get(BILLS)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(BILLS + "/778899001")).andExpect(status().isUnauthorized());
        mockMvc.perform(post(BILLS).contentType(MediaType.APPLICATION_JSON)
            .content("{}")).andExpect(status().isUnauthorized());
        mockMvc.perform(post(BILLS + "/778899001").contentType(MediaType.APPLICATION_JSON)
            .content("{}")).andExpect(status().isUnauthorized());

        assertEquals(1L, billRepository.count());
        assertEquals(0L, purchaseRepository.count());
    }

    @Test
    void blockedWaiterTokenCannotReadInvoicesOrCreateCheckout() throws Exception {
        String token = jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES);
        ApplicationUser waiter = userRepository.getUserByEmail(DEFAULT_USER);
        waiter.setBlocked(true);
        userRepository.saveAndFlush(waiter);

        mockMvc.perform(get(BILLS)
                .header(securityProperties.getAuthHeader(), token))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post(BILLS)
                .header(securityProperties.getAuthHeader(), token)
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());

        assertEquals(0L, billRepository.count());
        assertEquals(0L, purchaseRepository.count());
    }
}
