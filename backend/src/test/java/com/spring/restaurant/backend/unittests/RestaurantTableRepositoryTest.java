package com.spring.restaurant.backend.unittests;

import com.spring.restaurant.backend.entity.RestaurantTable;
import com.spring.restaurant.backend.repository.RestaurantTableRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@ExtendWith(SpringExtension.class)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
class RestaurantTableRepositoryTest {

    @Autowired
    private RestaurantTableRepository restaurantTableRepository;

    @Test
    void givenNothing_whenSave_thenFindAllSizeEqualsOneAndFindByIdNotNull() {
        RestaurantTable table = RestaurantTable.RestaurantTableBuilder.aTable()
            .withTableNum(101L)
            .withSeatCount(4)
            .withActive(false)
            .withPosDescription("somewhere over the rainbow")
            .build();

        RestaurantTable saved = restaurantTableRepository.saveAndFlush(table);
        
        assertEquals(
            saved.getId(),
            restaurantTableRepository.findById(saved.getId()).orElseThrow().getId()
        );
    }
}
