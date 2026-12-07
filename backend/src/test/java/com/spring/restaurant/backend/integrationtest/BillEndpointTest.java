package com.spring.restaurant.backend.integrationtest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.endpoint.dto.BillDto;
import com.spring.restaurant.backend.endpoint.dto.DishDto;
import com.spring.restaurant.backend.endpoint.mapper.BillMapper;
import com.spring.restaurant.backend.entity.Bill;
import com.spring.restaurant.backend.entity.Category;
import com.spring.restaurant.backend.entity.Dish;
import com.spring.restaurant.backend.repository.DishRepository;
import com.spring.restaurant.backend.security.JwtTokenizer;
import com.spring.restaurant.backend.repository.BillRepository;
import com.spring.restaurant.backend.repository.PurchaseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import java.time.LocalDateTime;
import java.util.List;

@ExtendWith(SpringExtension.class)
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class BillEndpointTest implements TestData {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JwtTokenizer jwtTokenizer;

    @Autowired
    private SecurityProperties securityProperties;

    @Autowired
    private BillRepository billRepository;

    @Autowired
    private PurchaseRepository purchaseRepository;

    @Autowired
    private DishRepository dishRepository;

    @Autowired
    private BillMapper billMapper;

    @AfterEach
    void cleanUpBillingData() {
        purchaseRepository.deleteAll();
        billRepository.deleteAll();
        dishRepository.deleteAll();
    }


    @Test
    void givenLargeInvoiceNumber_whenMappingToAndFromApiDto_thenAllDigitsArePreserved() {
        long invoiceNumber = 20261207123456789L;
        Bill bill = new Bill();
        bill.setInvoiceId(invoiceNumber);

        BillDto responseDto = billMapper.billToBillDto(bill);
        assertEquals("20261207123456789", responseDto.getInvoiceId());

        Bill requestEntity = billMapper.billDtoToBill(responseDto);
        assertEquals(invoiceNumber, requestEntity.getInvoiceId());
    }



    @Test
    void givenUnknownInvoiceNumber_whenRetrievingInvoice_thenNotFound() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/bills/{invoiceNumber}", "98765432101234567")
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.NOT_FOUND.value(), result.getResponse().getStatus());
    }

    @Test
    void givenExistingInvoices_whenListingBills_thenPdfBytesAreNotReturned() throws Exception {
        Bill bill = new Bill();
        bill.setInvoiceId(987654321L);
        bill.setPdf(new byte[]{1, 2, 3, 4});
        bill.setPaidAt(LocalDateTime.now());
        bill.setTotalCost(12.50);
        billRepository.saveAndFlush(bill);

        MvcResult result = mockMvc.perform(get("/api/v1/bills")
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), result.getResponse().getStatus());
        var invoices = objectMapper.readTree(result.getResponse().getContentAsString());
        assertTrue(invoices.isArray());
        assertEquals("987654321", invoices.get(0).get("invoiceId").asText());
        assertTrue(invoices.get(0).get("pdf") == null);
    }

    @Test
    void givenMismatchedInvoiceNumbers_whenBuyingDishes_thenBadRequest() throws Exception {
        BillDto billDto = new BillDto();
        billDto.setInvoiceId("20261207123456789");

        MvcResult result = mockMvc.perform(post("/api/v1/bills/{invoiceNumber}", "20261207123456790")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(billDto))
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.BAD_REQUEST.value(), result.getResponse().getStatus());
    }


    @Test
    void givenValidCheckout_whenBuyingDishes_thenServerAllocatesUniqueInvoiceNumbers() throws Exception {
        Dish dish = new Dish();
        dish.setName("Sequence test dish");
        dish.setPrice(1250L);
        dish.setCategory(Category.FOOD);
        Dish savedDish = dishRepository.save(dish);

        DishDto dishDto = new DishDto();
        dishDto.setId(savedDish.getId());
        dishDto.setName(savedDish.getName());
        dishDto.setPrice(savedDish.getPrice());
        dishDto.setCategory(savedDish.getCategory().name());

        BillDto firstBill = new BillDto();
        firstBill.setPaidAt(LocalDateTime.now());
        firstBill.setDishes(List.of(dishDto));

        MvcResult firstResult = mockMvc.perform(post("/api/v1/bills")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(firstBill))
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), firstResult.getResponse().getStatus());
        var firstPurchases = objectMapper.readTree(firstResult.getResponse().getContentAsString());
        String firstInvoiceId = firstPurchases.get(0).get("invoiceId").asText();
        assertTrue(firstInvoiceId.matches("[0-9]+"));
        assertNotNull(billRepository.findByInvoiceId(Long.parseLong(firstInvoiceId)));

        BillDto secondBill = new BillDto();
        secondBill.setPaidAt(LocalDateTime.now());
        secondBill.setDishes(List.of(dishDto));

        MvcResult secondResult = mockMvc.perform(post("/api/v1/bills")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(secondBill))
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), secondResult.getResponse().getStatus());
        var secondPurchases = objectMapper.readTree(secondResult.getResponse().getContentAsString());
        String secondInvoiceId = secondPurchases.get(0).get("invoiceId").asText();
        assertNotEquals(firstInvoiceId, secondInvoiceId);
        assertNotNull(billRepository.findByInvoiceId(Long.parseLong(secondInvoiceId)));
    }

    @Test
    void givenExistingBillIdInNewCheckout_whenBuying_thenOriginalInvoiceIsPreserved() throws Exception {
        Bill historical = new Bill();
        historical.setInvoiceId(87654321098765L);
        historical.setPdf(new byte[]{1, 2, 3});
        historical.setPaidAt(LocalDateTime.now().minusDays(1));
        historical.setTotalCost(11.25);
        Bill original = billRepository.saveAndFlush(historical);

        Dish dish = new Dish();
        dish.setName("New checkout dish");
        dish.setCategory(Category.FOOD);
        dish.setPrice(1500L);
        Dish savedDish = dishRepository.saveAndFlush(dish);

        DishDto dishDto = new DishDto();
        dishDto.setId(savedDish.getId());
        dishDto.setName(savedDish.getName());
        dishDto.setCategory(savedDish.getCategory().name());
        dishDto.setPrice(savedDish.getPrice());

        BillDto request = new BillDto();
        request.setId(original.getId()); // Client-controlled persisted ID must never update a historical invoice.
        request.setPaidAt(LocalDateTime.now());
        request.setDishes(List.of(dishDto));

        MvcResult result = mockMvc.perform(post("/api/v1/bills")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(request))
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), result.getResponse().getStatus());
        assertEquals(2L, billRepository.count());
        assertEquals(1L, purchaseRepository.count());

        Bill preserved = billRepository.findById(original.getId()).orElseThrow();
        assertEquals(87654321098765L, preserved.getInvoiceId());
        assertEquals(11.25, preserved.getTotalCost());
        assertTrue(java.util.Arrays.equals(new byte[]{1, 2, 3}, preserved.getPdf()));

        String newInvoiceId = objectMapper.readTree(result.getResponse().getContentAsString())
            .get(0).get("invoiceId").asText();
        assertNotEquals("87654321098765", newInvoiceId);
        assertNotEquals(original.getId(), billRepository.findByInvoiceId(Long.parseLong(newInvoiceId)).getId());
    }

    @Test
    void givenExistingInvoiceNumber_whenLegacyCheckoutRepeated_thenRejectWithoutNewPurchases() throws Exception {
        Bill existing = new Bill();
        existing.setInvoiceId(87654321098764L);
        existing.setPaidAt(LocalDateTime.now().minusDays(1));
        existing.setPdf(new byte[]{4, 5, 6});
        existing.setTotalCost(22.50);
        billRepository.saveAndFlush(existing);

        Dish dish = new Dish();
        dish.setName("Duplicate checkout test dish");
        dish.setPrice(1500L);
        dish.setCategory(Category.FOOD);
        Dish savedDish = dishRepository.saveAndFlush(dish);

        DishDto dishDto = new DishDto();
        dishDto.setId(savedDish.getId());
        dishDto.setName(savedDish.getName());
        dishDto.setPrice(savedDish.getPrice());
        dishDto.setCategory(savedDish.getCategory().name());

        BillDto repeatedCheckout = new BillDto();
        repeatedCheckout.setInvoiceId("87654321098764");
        repeatedCheckout.setPaidAt(LocalDateTime.now());
        repeatedCheckout.setDishes(List.of(dishDto));

        MvcResult result = mockMvc.perform(post("/api/v1/bills/{invoiceNumber}", "87654321098764")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(repeatedCheckout))
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY.value(), result.getResponse().getStatus());
        assertEquals(1L, billRepository.count());
        assertEquals(0L, purchaseRepository.count());
        Bill preserved = billRepository.findByInvoiceId(87654321098764L);
        assertNotNull(preserved);
        assertTrue(java.util.Arrays.equals(new byte[]{4, 5, 6}, preserved.getPdf()));
        assertEquals(22.50, preserved.getTotalCost());
    }

    @Test
    void givenNoDishes_whenBuying_thenValidationErrorAndNoRecordsCreated() throws Exception {
        long billsBefore = billRepository.count();
        long purchasesBefore = purchaseRepository.count();

        BillDto billDto = new BillDto();
        billDto.setPaidAt(java.time.LocalDateTime.now());

        MvcResult result = mockMvc.perform(post("/api/v1/bills")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(billDto))
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY.value(), result.getResponse().getStatus());
        assertEquals(billsBefore, billRepository.count());
        assertEquals(purchasesBefore, purchaseRepository.count());
    }

}
