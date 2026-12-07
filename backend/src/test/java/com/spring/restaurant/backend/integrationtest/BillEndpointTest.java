package com.spring.restaurant.backend.integrationtest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.endpoint.dto.BillDto;
import com.spring.restaurant.backend.security.JwtTokenizer;
import com.spring.restaurant.backend.repository.BillRepository;
import com.spring.restaurant.backend.repository.PurchaseRepository;
import org.junit.jupiter.api.Test;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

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
    void givenNoDishes_whenBuying_thenValidationErrorAndNoRecordsCreated() throws Exception {
        long billsBefore = billRepository.count();
        long purchasesBefore = purchaseRepository.count();

        BillDto billDto = new BillDto();
        billDto.setInvoiceId("20261207123456789");
        billDto.setPaidAt(java.time.LocalDateTime.now());

        MvcResult result = mockMvc.perform(post("/api/v1/bills/{invoiceNumber}", "20261207123456789")
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(billDto))
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY.value(), result.getResponse().getStatus());
        assertEquals(billsBefore, billRepository.count());
        assertEquals(purchasesBefore, purchaseRepository.count());
    }

}
