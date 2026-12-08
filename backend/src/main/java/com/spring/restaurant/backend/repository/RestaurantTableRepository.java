package com.spring.restaurant.backend.repository;

import com.spring.restaurant.backend.entity.RestaurantTable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import jakarta.persistence.LockModeType;
import java.util.List;

@Repository
public interface RestaurantTableRepository extends JpaRepository<RestaurantTable, Long> {
    /**
     * Serializes assignment of the next unused table number across transactions
     * and service instances. This lock also waits for ordinary table writers;
     * unlike an advisory lock, they do not have to opt in to this protocol.
     * Must be called at the start of a surrounding write transaction.
     */
    @Modifying
    @Query(value = "LOCK TABLE restaurant_table IN SHARE ROW EXCLUSIVE MODE", nativeQuery = true)
    void lockTableNumberAllocation();

    /**
     * Locks selected tables in a stable order so concurrent reservation writes
     * for the same tables are serialized until the surrounding transaction ends.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM RestaurantTable t WHERE t.id IN :ids ORDER BY t.id")
    List<RestaurantTable> findAllByIdInForUpdate(@Param("ids") List<Long> ids);

    /**
     * Get number of reservations for the specified table which are in future or currently active.
     * @param id ID of table
     * @return number of rows
     */
    @Query(value = "SELECT COUNT(*) FROM (SELECT * FROM CONTAINS_TABLES WHERE restaurant_table_id=:id) c JOIN RESERVATION r ON c.reservation_id = r.id AND END_DATE_TIME >= now();", nativeQuery = true)
    Long findReservationsForTableWithIdIEndingInFuture(@Param("id") Long id);

    @Query(value = "SELECT COUNT(*) FROM CONTAINS_TABLES WHERE restaurant_table_id = :id", nativeQuery = true)
    Long countReservationsForTable(@Param("id") Long id);

    @Query(value = "SELECT reservation_id FROM (SELECT * FROM CONTAINS_TABLES WHERE restaurant_table_id=:id) c JOIN RESERVATION r ON c.reservation_id = r.id AND r.end_date_time >= now()", nativeQuery = true)
    List<Long> findReservationIdsOfReservationsInFutureForTableWithId(@Param("id") Long id);

    /**
     * Is intended to be used for finding free and active tables.
     * @param tableNumbersOfReservedTables the table numbers of the already reserved tables.
     * @returns free and active tables.
     */
   @Query(value = "SELECT * from RESTAURANT_TABLE where table_num NOT IN (:tableNumbersOfReservedTables) AND active = TRUE", nativeQuery = true)
    List<RestaurantTable> findActiveTablesNotIn(@Param("tableNumbersOfReservedTables") List<Long> tableNumbersOfReservedTables);

    @Query(value= "SELECT COUNT(*) FROM RESTAURANT_TABLE t WHERE t.table_num = :table_num", nativeQuery = true)
    Long findNumberOfTablesWithTableNum(@Param("table_num") Long tableNum);

    @Query(value = """
        SELECT * FROM RESTAURANT_TABLE
        WHERE active = TRUE
        """, nativeQuery = true)
    List<RestaurantTable> findAllActiveTables();

    default List<RestaurantTable> findAvailableTables(List<Long> tableNumbersOfReservedTables) {
        if (tableNumbersOfReservedTables == null || tableNumbersOfReservedTables.isEmpty()) {
            return findAllActiveTables();
        } else {
            return findActiveTablesNotIn(tableNumbersOfReservedTables);
        }
    }
}
