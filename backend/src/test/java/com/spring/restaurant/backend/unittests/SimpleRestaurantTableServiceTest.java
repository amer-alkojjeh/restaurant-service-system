package com.spring.restaurant.backend.unittests;

import com.spring.restaurant.backend.entity.RestaurantTable;
import com.spring.restaurant.backend.entity.Point;
import com.spring.restaurant.backend.repository.RestaurantTableRepository;
import com.spring.restaurant.backend.service.impl.SimpleRestaurantTableService;
import com.spring.restaurant.backend.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.LinkedList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import com.spring.restaurant.backend.exception.DependentDataException;
import static org.mockito.Mockito.*;
import java.util.Collections;

class SimpleRestaurantTableServiceTest {

    private SimpleRestaurantTableService restaurantTableService;

    @Mock
    private RestaurantTableRepository  restaurantTableRepository;

    @Mock
    private Validator validator;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.initMocks(this);
        restaurantTableService = new SimpleRestaurantTableService(restaurantTableRepository, validator);
    }

    @Test
    void givenOneTableinRepo_whenfindAll_thenTableListReturnedContainsOneElement() {
        RestaurantTable table = new RestaurantTable();
        LinkedList<RestaurantTable> tablesData = new LinkedList<>();
        tablesData.add(table);

        when(restaurantTableRepository.findAll()).thenReturn(tablesData);

        List<RestaurantTable> tables = restaurantTableService.findAll();

        assertEquals(tables.size(), 1);
        verify(restaurantTableRepository, times(1)).findAll();//make sure findAll() was called only once
    }

    @Test
    void givenOneTableinRepo_whenfindOneById_thenTableReturnedEqualToTableFromRepo() {
        RestaurantTable tableData = new RestaurantTable();

        when(restaurantTableRepository.findById(1L)).thenReturn(Optional.of(tableData));

        RestaurantTable table = restaurantTableService.findOne(1L);

        assertEquals(table, tableData);
        verify(restaurantTableRepository, times(1)).findById(1L);
    }

    @Test
    void givenNothing_whenAddOneTable_thenTableReturnedEqualToTableGiven() {
        RestaurantTable tableInput = RestaurantTable.RestaurantTableBuilder.aTable()
            .withId(1L)
            .withTableNum(100L)
            .withSeatCount(2)
            .withPosDescription("somewhere")
            .withActive(false)
            .build();

        when(restaurantTableRepository.save(tableInput)).thenReturn(tableInput);

        RestaurantTable tableOutput = restaurantTableService.add(tableInput);

        assertEquals(tableInput, tableOutput);
        verify(restaurantTableRepository, times(1)).save(tableInput);
    }

    @Test
    void givenOneTable_WhenUpdateWithAllValuesChanged_ReturnedTableValuesAllChanged() {
        RestaurantTable tableInput = RestaurantTable.RestaurantTableBuilder.aTable()
            .withId(1L)
            .withTableNum(100L)
            .withSeatCount(2)
            .withPosDescription("somewhere")
            .withActive(false)
            .build();

        RestaurantTable inputCopy = new RestaurantTable(tableInput);
        when(restaurantTableRepository.findAllByIdInForUpdate(Collections.singletonList(1L))).thenReturn(List.of(inputCopy));
        RestaurantTable tableUpdate = RestaurantTable.RestaurantTableBuilder.aTable()
            .withId(1L)
            .withTableNum(200L)
            .withSeatCount(4)
            .withPosDescription("nowhere")
            .withActive(false)
            .build();
        when(restaurantTableRepository.save(inputCopy)).thenReturn(inputCopy);

        RestaurantTable tableOutput = restaurantTableService.update(tableUpdate);
        assertNotEquals(tableInput, tableOutput);
        assertEquals(tableUpdate, tableOutput);
    }

    @Test
    void givenActiveTable_whenFullUpdateDeactivatesIt_thenRejectWithoutSaving() {
        RestaurantTable existing = RestaurantTable.RestaurantTableBuilder.aTable()
            .withId(1L).withTableNum(100L).withSeatCount(4)
            .withActive(true).build();
        RestaurantTable update = RestaurantTable.RestaurantTableBuilder.aTable()
            .withId(1L).withTableNum(100L).withSeatCount(4)
            .withActive(false).build();
        when(restaurantTableRepository.findAllByIdInForUpdate(Collections.singletonList(1L)))
            .thenReturn(List.of(existing));

        assertThrows(DependentDataException.class, () -> restaurantTableService.update(update));
        verify(restaurantTableRepository, never()).save(any(RestaurantTable.class));
        assertEquals(true, existing.getActive());
    }
    @Test
    void addWithExistingCoordinateIdPersistsAnIndependentPoint() {
        RestaurantTable input = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(101L).withSeatCount(2).withActive(true).build();
        Point coordinates = new Point(12.5, 24.5);
        coordinates.setId(99L);
        input.setCenterCoordinates(coordinates);
        when(restaurantTableRepository.save(any(RestaurantTable.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        RestaurantTable saved = restaurantTableService.add(input);

        assertNull(saved.getCenterCoordinates().getId());
        assertNotSame(coordinates, saved.getCenterCoordinates());
        assertEquals(12.5, saved.getCenterCoordinates().getX());
        assertEquals(24.5, saved.getCenterCoordinates().getY());
        assertEquals(99L, coordinates.getId());
    }

    @Test
    void coordinatePatchDoesNotReuseCallerSuppliedPointId() {
        RestaurantTable stored = RestaurantTable.RestaurantTableBuilder.aTable()
            .withId(7L).withTableNum(101L).withSeatCount(2).withActive(true).build();
        Point original = new Point(1.0, 2.0);
        original.setId(50L);
        stored.setCenterCoordinates(original);
        RestaurantTable patch = new RestaurantTable();
        patch.setId(7L);
        Point incoming = new Point(3.0, 4.0);
        incoming.setId(50L);
        patch.setCenterCoordinates(incoming);
        when(restaurantTableRepository.findAllByIdInForUpdate(Collections.singletonList(7L)))
            .thenReturn(List.of(stored));
        when(restaurantTableRepository.save(any(RestaurantTable.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        restaurantTableService.setCoordinates(patch);

        assertNotSame(original, stored.getCenterCoordinates());
        assertNull(stored.getCenterCoordinates().getId());
        assertEquals(3.0, stored.getCenterCoordinates().getX());
        assertEquals(4.0, stored.getCenterCoordinates().getY());
        assertEquals(50L, original.getId());
        assertEquals(1.0, original.getX());
        assertEquals(2.0, original.getY());
    }

    @Test
    void cloneLocksNumberAllocationBeforeLookingForFreeNumbers() {
        RestaurantTable source = RestaurantTable.RestaurantTableBuilder.aTable()
            .withId(7L).withTableNum(41L).withSeatCount(4).withActive(true).build();
        Point coordinates = new Point(2.5, 3.5);
        coordinates.setId(99L);
        source.setCenterCoordinates(coordinates);
        when(restaurantTableRepository.findById(7L)).thenReturn(Optional.of(source));
        when(restaurantTableRepository.findNumberOfTablesWithTableNum(42L)).thenReturn(1L);
        when(restaurantTableRepository.findNumberOfTablesWithTableNum(43L)).thenReturn(0L);
        when(restaurantTableRepository.save(any(RestaurantTable.class)))
            .thenAnswer(invocation -> invocation.getArgument(0));

        RestaurantTable clone = restaurantTableService.clone(7L);

        assertNull(clone.getId());
        assertEquals(43L, clone.getTableNum());
        assertNotSame(coordinates, clone.getCenterCoordinates());
        assertNull(clone.getCenterCoordinates().getId());
        assertEquals(2.5, clone.getCenterCoordinates().getX());
        assertEquals(3.5, clone.getCenterCoordinates().getY());

        org.mockito.InOrder ordered = inOrder(restaurantTableRepository);
        ordered.verify(restaurantTableRepository).lockTableNumberAllocation();
        ordered.verify(restaurantTableRepository).findById(7L);
        ordered.verify(restaurantTableRepository).findNumberOfTablesWithTableNum(42L);
        ordered.verify(restaurantTableRepository).findNumberOfTablesWithTableNum(43L);
        ordered.verify(restaurantTableRepository).save(clone);
    }

    @Test
    void cloneAtMaximumTableNumberRejectsInsteadOfOverflowing() {
        RestaurantTable source = RestaurantTable.RestaurantTableBuilder.aTable()
            .withId(9L).withTableNum(Long.MAX_VALUE).withSeatCount(4)
            .withActive(true).build();
        when(restaurantTableRepository.findById(9L)).thenReturn(Optional.of(source));

        assertThrows(DependentDataException.class, () -> restaurantTableService.clone(9L));
        verify(restaurantTableRepository).lockTableNumberAllocation();
        verify(restaurantTableRepository, never()).findNumberOfTablesWithTableNum(anyLong());
        verify(restaurantTableRepository, never()).save(any(RestaurantTable.class));
    }

}
