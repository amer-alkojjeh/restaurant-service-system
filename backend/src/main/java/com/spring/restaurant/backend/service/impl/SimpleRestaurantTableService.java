package com.spring.restaurant.backend.service.impl;

import com.spring.restaurant.backend.entity.Point;
import com.spring.restaurant.backend.entity.Reservation;
import com.spring.restaurant.backend.entity.RestaurantTable;
import com.spring.restaurant.backend.exception.NotFoundException;
import com.spring.restaurant.backend.exception.DependentDataException;
import com.spring.restaurant.backend.repository.RestaurantTableRepository;
import com.spring.restaurant.backend.service.RestaurantTableService;
import com.spring.restaurant.backend.util.TableSuggestionStrategy;
import com.spring.restaurant.backend.util.impl.SimpleTableSuggestionStrategy;
import com.spring.restaurant.backend.validation.Validator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import jakarta.transaction.Transactional;
import java.lang.invoke.MethodHandles;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class SimpleRestaurantTableService implements RestaurantTableService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());
    private final RestaurantTableRepository restaurantTableRepository;
    private final Validator validator;

    @Autowired
    private SimpleReservationService reservationService;

    public SimpleRestaurantTableService(RestaurantTableRepository restaurantTableRepository,  Validator validator) {
        this.restaurantTableRepository = restaurantTableRepository;
        this.validator = validator;
    }

    @Override
    public List<RestaurantTable> findAll() {
        LOGGER.debug("Find all tables");
        return restaurantTableRepository.findAll();
    }

    @Override
    public RestaurantTable findOne(Long id) {
        LOGGER.debug("Find table with id {}", id);
        Optional<RestaurantTable> tableOptional = restaurantTableRepository.findById(id);
        if (tableOptional.isPresent()) {
            return tableOptional.get();
        }
        else throw new NotFoundException(String.format("Could not find table with id %s", id));
    }

    @Override
    public RestaurantTable add(RestaurantTable restaurantTable) {
        LOGGER.debug("Save table");
        // The POST route always inserts a new table, regardless of an ID supplied by the caller.
        restaurantTable.setId(null);
        restaurantTable.setCenterCoordinates(copyCoordinatesWithoutId(restaurantTable.getCenterCoordinates()));
        return restaurantTableRepository.save(restaurantTable);
    }

    @Override
    @Transactional
    public RestaurantTable update(RestaurantTable updatedTable) {
        Long id = updatedTable.getId();
        LOGGER.debug("update table with id {}", id);
        RestaurantTable tableFound = findTableForUpdate(id);
        if (!Objects.equals(tableFound.getActive(), updatedTable.getActive())) {
            throw new DependentDataException(
                "Table active status must be changed through the dedicated status endpoint.");
        }
        tableFound.setTableNum(updatedTable.getTableNum());
        tableFound.setSeatCount(updatedTable.getSeatCount());
        tableFound.setPosDescription(updatedTable.getPosDescription());
        tableFound.setActive(updatedTable.getActive());
        tableFound.setCenterCoordinates(copyCoordinatesWithoutId(updatedTable.getCenterCoordinates()));
        return restaurantTableRepository.save(tableFound);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        LOGGER.debug("delete table with id {}", id);
        findTableForUpdate(id);

        if (restaurantTableRepository.countReservationsForTable(id) > 0) {
            throw new DependentDataException(
                "Cannot delete table: reservation history references this table. Deactivate it instead.");
        }

        restaurantTableRepository.deleteById(id);
    }

    @Override
    @Transactional
    public RestaurantTable setActive(RestaurantTable partialUpdate) {
        Long id = partialUpdate.getId();
        Boolean active = partialUpdate.getActive();
        LOGGER.debug("set active of table with id {} to {}", id, active);
        RestaurantTable tableFound = findTableForUpdate(id);
        if (!partialUpdate.getActive()) {
            List<Long> reservationIds =
                restaurantTableRepository.findReservationIdsOfReservationsInFutureForTableWithId(id);

            // A reservation spanning several tables must not disappear merely because
            // one of its tables is deactivated. Reject the operation before deleting
            // ANY reservations, so callers can reassign or cancel the booking explicitly.
            for (Long reservationId : reservationIds) {
                Reservation reservation = reservationService.findOne(reservationId);
                if (reservation.getRestaurantTables().size() > 1) {
                    throw new DependentDataException(
                        "Cannot deactivate table: a future reservation uses multiple tables. "
                            + "Reassign or cancel that reservation first.");
                }
            }

            // Preserve the established behavior for reservations involving this table alone.
            for (Long reservationId : reservationIds) {
                reservationService.deleteReservationById(reservationId);
            }
        }
        tableFound.setActive(active);
        return restaurantTableRepository.save(tableFound);
    }


    private RestaurantTable findTableForUpdate(Long id) {
        List<RestaurantTable> lockedTables = restaurantTableRepository.findAllByIdInForUpdate(
            Collections.singletonList(id));
        if (lockedTables.isEmpty()) {
            throw new NotFoundException(String.format("Could not find table with id %s", id));
        }
        return lockedTables.get(0);
    }

    @Override
    public List<RestaurantTable> findTableSuggestion(Integer numberOfGuests, Long idOfReservationToIgnore,  LocalDateTime startDateTime, LocalDateTime endDateTime) {

        validator.validateNumberOfGuests(numberOfGuests);
        validator.validateStartAndEndDateTime(startDateTime, endDateTime);

        List<RestaurantTable> freeTables = getFreeTables(idOfReservationToIgnore, startDateTime, endDateTime);

        validator.validateSufficientSeatsFor(numberOfGuests, freeTables);

        // TODO: maybe allow the user to select a strategy
        TableSuggestionStrategy strategy = new SimpleTableSuggestionStrategy();
        return strategy.getSuggestedTables(numberOfGuests, freeTables);

    }

    private List<RestaurantTable> getFreeTables(Long idOfReservationToIgnore, LocalDateTime startDateTime, LocalDateTime endDateTime){
        List<Reservation> conflictReservations = reservationService.findByStartAndEndDateTime(startDateTime, endDateTime);
        Set<Long> tableNumbersOfReservedTables = new HashSet<Long>();


        for(Reservation conflictReservation: conflictReservations){

            if( null != idOfReservationToIgnore && Objects.equals(conflictReservation.getId(), idOfReservationToIgnore)){
                continue;
            }

            for(RestaurantTable table: conflictReservation.getRestaurantTables()){
                tableNumbersOfReservedTables.add(table.getTableNum());
            }
        }

        return restaurantTableRepository.findAvailableTables(new ArrayList<Long>(tableNumbersOfReservedTables));

    }

    @Override
    @Transactional
    public RestaurantTable clone(Long id) {
        // Acquire the PostgreSQL table-write lock before reading either the source
        // or a free table number. The lock is held until this transaction commits.
        restaurantTableRepository.lockTableNumberAllocation();

        RestaurantTable tableFound = restaurantTableRepository.findById(id)
            .orElseThrow(() -> new NotFoundException(
                String.format("Clone failed: No table with supplied ID %s was found!", id)));

        long candidate = tableFound.getTableNum();
        Long availableNumber = null;
        while (candidate < Long.MAX_VALUE) {
            candidate++;
            if (restaurantTableRepository.findNumberOfTablesWithTableNum(candidate) == 0L) {
                availableNumber = candidate;
                break;
            }
        }
        if (availableNumber == null) {
            throw new DependentDataException(
                "Cannot clone table: no higher table number is available.");
        }

        RestaurantTable tableClone = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(availableNumber)
            .withActive(tableFound.getActive())
            .withPosDescription(tableFound.getPosDescription())
            .withSeatCount(tableFound.getSeatCount())
            .build();

        tableClone.setCenterCoordinates(
            copyCoordinatesWithoutId(tableFound.getCenterCoordinates()));
        return restaurantTableRepository.save(tableClone);
    }

    @Override
    @Transactional
    public RestaurantTable setCoordinates(RestaurantTable partialUpdate) {
        Long id = partialUpdate.getId();
        Point coordinates = partialUpdate.getCenterCoordinates();
        LOGGER.debug("set coordinates of table with id {} to {}", id , coordinates);
        RestaurantTable tableFound = findTableForUpdate(id);
        tableFound.setCenterCoordinates(copyCoordinatesWithoutId(coordinates));
        return restaurantTableRepository.save(tableFound);
    }


    /**
     * Coordinates are value input, not a reference to an existing persisted Point.
     * Never cascade a caller-controlled nested ID into an existing Point record.
     */
    private static Point copyCoordinatesWithoutId(Point coordinates) {
        return coordinates == null ? null : new Point(coordinates.getX(), coordinates.getY());
    }
}
