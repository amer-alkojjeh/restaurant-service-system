package com.spring.restaurant.backend.endpoint.dto;

import java.time.LocalDateTime;

/**
 * Lightweight invoice list response. PDF bytes are loaded only by the
 * dedicated invoice-download endpoint.
 */
public class BillSummaryDto {
    private Long id;
    private String invoiceId;
    private LocalDateTime paidAt;
    private Double totalCost;
    private String reservationStartedAt;
    private String servedTables;

    public BillSummaryDto(Long id, String invoiceId, LocalDateTime paidAt, Double totalCost,
                          String reservationStartedAt, String servedTables) {
        this.id = id;
        this.invoiceId = invoiceId;
        this.paidAt = paidAt;
        this.totalCost = totalCost;
        this.reservationStartedAt = reservationStartedAt;
        this.servedTables = servedTables;
    }

    public Long getId() { return id; }
    public String getInvoiceId() { return invoiceId; }
    public LocalDateTime getPaidAt() { return paidAt; }
    public Double getTotalCost() { return totalCost; }
    public String getReservationStartedAt() { return reservationStartedAt; }
    public String getServedTables() { return servedTables; }
}
