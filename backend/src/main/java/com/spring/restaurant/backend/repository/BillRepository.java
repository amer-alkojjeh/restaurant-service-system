package com.spring.restaurant.backend.repository;

import com.spring.restaurant.backend.entity.Bill;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface BillRepository extends JpaRepository<Bill, Long> {

    /**
     *
     * @param invoiceId of the bill
     * @return the founded bill with invoiceId
     */
    Bill findByInvoiceId(Long invoiceId);

    Bill findByCheckoutKey(String checkoutKey);

    /**
     * A transaction-scoped PostgreSQL advisory lock serializes submissions
     * using the same checkout identity even before its invoice row exists.
     * The unique database index is an additional integrity safeguard.
     */
    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(?1)", nativeQuery = true)
    Integer acquireCheckoutLock(Long lockId);

    @Query(value = "SELECT nextval('invoice_id_seq')", nativeQuery = true)
    Long nextInvoiceId();

    @Query("SELECT b.id AS id, b.invoiceId AS invoiceId, b.paidAt AS paidAt, " +
        "b.totalCost AS totalCost, b.reservationStartedAt AS reservationStartedAt, " +
        "b.servedTables AS servedTables FROM Bill b")
    List<BillSummaryProjection> findAllSummaries();

    interface BillSummaryProjection {
        Long getId();
        Long getInvoiceId();
        LocalDateTime getPaidAt();
        Double getTotalCost();
        String getReservationStartedAt();
        String getServedTables();
    }

}
