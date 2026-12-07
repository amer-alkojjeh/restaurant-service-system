package com.spring.restaurant.backend.unittests;

import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.entity.Dish;
import com.spring.restaurant.backend.repository.DishRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(SpringExtension.class)
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
public class DishRepositoryTest implements TestData {

    @Autowired
    private DishRepository dishRepository;

    @Test
    public void givenNothing_whenSaveDish_thenFindListWithOneElementAndFindDishById() {
        Dish dish = Dish.DishBuilder.aDish()
            .withName(TEST_DISH_NAME)
            .withPrice(TEST_DISH_PRICE)
            .build();

        long existingDishCount = dishRepository.count();
        Dish savedDish = dishRepository.saveAndFlush(dish);

        assertAll(
            () -> assertEquals(existingDishCount + 1, dishRepository.count()),
            () -> assertTrue(dishRepository.findById(savedDish.getId()).isPresent())
        );
    }
}
