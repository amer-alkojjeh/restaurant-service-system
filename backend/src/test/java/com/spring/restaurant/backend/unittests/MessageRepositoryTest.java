package com.spring.restaurant.backend.unittests;

import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.entity.Message;
import com.spring.restaurant.backend.repository.MessageRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(SpringExtension.class)
// This test slice annotation is used instead of @SpringBootTest to load only repository beans instead of
// the entire application context
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
public class MessageRepositoryTest implements TestData {

    @Autowired
    private MessageRepository messageRepository;

    @Test
    public void whenSaveMessage_thenFindPersistedMessageById() {
        Message message = Message.MessageBuilder.aMessage()
            .withTitle(TEST_NEWS_TITLE)
            .withSummary(TEST_NEWS_SUMMARY)
            .withText(TEST_NEWS_TEXT)
            .withPublishedAt(TEST_NEWS_PUBLISHED_AT)
            .build();

        Message saved = messageRepository.saveAndFlush(message);

        assertAll(
            () -> assertNotNull(saved.getId()),
            () -> assertEquals(TEST_NEWS_TITLE,
                messageRepository.findById(saved.getId()).orElseThrow().getTitle())
        );
    }

}
