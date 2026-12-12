package com.spring.restaurant.backend.endpoint;

import com.spring.restaurant.backend.endpoint.dto.BillDto;
import com.spring.restaurant.backend.endpoint.dto.BillSummaryDto;
import com.spring.restaurant.backend.endpoint.dto.PurchaseDto;
import com.spring.restaurant.backend.exception.NotFoundException;
import com.spring.restaurant.backend.endpoint.mapper.BillMapper;
import com.spring.restaurant.backend.endpoint.mapper.DishMapper;
import com.spring.restaurant.backend.endpoint.mapper.PurchaseMapper;
import com.spring.restaurant.backend.service.BillService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.xml.bind.ValidationException;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.annotation.Secured;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@RestController
@RequestMapping(value = "/api/v1/bills")
@Tag(name = "Bills")
@Secured({"ROLE_ADMIN", "ROLE_USER"})
@Slf4j
public class BillEndpoint {

    private static final Logger LOGGER = LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());
    private final BillService billService;
    private final PurchaseMapper purchaseMapper;
    private final DishMapper dishMapper;
    private final BillMapper billMapper;

    @Autowired
    public BillEndpoint(BillService billService, PurchaseMapper purchaseMapper, DishMapper dishMapper, BillMapper billMapper) {
        this.billService = billService;
        this.purchaseMapper = purchaseMapper;
        this.dishMapper = dishMapper;
        this.billMapper = billMapper;
    }

    @ResponseStatus(HttpStatus.OK)
    @PostMapping({"", "/"})
    @Operation(summary = "Buy dishes and allocate an invoice number")
    public List<PurchaseDto> buyDishes(@RequestBody BillDto billDto,
                                       @RequestHeader(value = "Idempotency-Key", required = false)
                                       String idempotencyKey) {
        if (billDto != null) {
            billDto.setInvoiceId(null);
        }
        return createBill(billDto, idempotencyKey);
    }

    /**
     * Backward-compatible route for existing clients. The supplied identifier
     * is checked for request consistency and retained for this legacy route.
     * New clients should use the collection endpoint and let PostgreSQL allocate
     * the invoice number.
     */
    @ResponseStatus(HttpStatus.OK)
    @Secured("ROLE_ADMIN")
    @PostMapping("/{invoiceNumber}")
    @Operation(summary = "Buy dishes using the legacy invoice route")
    public List<PurchaseDto> buyDishesLegacy(@RequestBody BillDto billDto,
                                             @PathVariable("invoiceNumber") String invoiceId) {
        if (billDto == null || billDto.getInvoiceId() == null || !invoiceId.equals(billDto.getInvoiceId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "The invoice number in the URL must match the invoice number in the request body.");
        }
        return createBill(billDto, null);
    }

    private List<PurchaseDto> createBill(BillDto billDto, String idempotencyKey) {
        if (billDto == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invoice details are required.");
        }
        if (idempotencyKey != null) {
            try {
                String canonical = UUID.fromString(idempotencyKey).toString();
                if (!canonical.equalsIgnoreCase(idempotencyKey)) {
                    throw new IllegalArgumentException("Invalid UUID representation");
                }
                idempotencyKey = canonical;
            } catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Idempotency-Key must be a canonical UUID.");
            }
        }
        try {
            return purchaseMapper.purchasesToPurchasesDto(
                billService.buyDishes(billMapper.billDtoToBill(billDto), idempotencyKey));
        } catch (ValidationException e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, e.getMessage());
        }
    }

    @ResponseStatus(HttpStatus.OK)
    @GetMapping({"", "/"})
    @Operation(summary = "Get all Bills")
    public List<BillSummaryDto> getAllBills() {
        LOGGER.info("GET /api/v1/bills");
        return billService.getAllBillSummaries().stream()
            .map(bill -> new BillSummaryDto(
                bill.getId(),
                String.valueOf(bill.getInvoiceId()),
                bill.getPaidAt(),
                bill.getTotalCost(),
                bill.getReservationStartedAt(),
                bill.getServedTables()))
            .collect(Collectors.toList());
    }

    @ResponseStatus(HttpStatus.OK)
    @GetMapping(value = "/{invoiceNumber}")
    @Operation(summary = "Get bill by invoice number")
    public BillDto getBillByInvoiceNumber(@PathVariable("invoiceNumber") Long invoiceId) {
        LOGGER.info("GET /api/v1/bills/{invoiceNumber}");
        var bill = billService.getBillByInvoiceId(invoiceId);
        if (bill == null) {
            throw new NotFoundException("Invoice not found.");
        }
        return billMapper.billToBillDto(bill);
    }
}
