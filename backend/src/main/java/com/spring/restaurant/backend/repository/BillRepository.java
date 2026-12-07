package com.spring.restaurant.backend.repository;

import com.spring.restaurant.backend.entity.Bill;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;

@Repository
public interface BillRepository extends JpaRepository<Bill, Long> {

    /**
     *
     * @param invoiceId of the bill
     * @return the founded bill with invoiceId
     */
    Bill findByInvoiceId(Long invoiceId);

    @Query(value = "SELECT nextval('invoice_id_seq')", nativeQuery = true)
    Long nextInvoiceId();

}
