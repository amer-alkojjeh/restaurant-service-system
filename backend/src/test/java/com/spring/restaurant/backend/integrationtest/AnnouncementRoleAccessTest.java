package com.spring.restaurant.backend.integrationtest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.entity.ApplicationUser;
import com.spring.restaurant.backend.entity.Message;
import com.spring.restaurant.backend.repository.MessageRepository;
import com.spring.restaurant.backend.repository.UserRepository;
import com.spring.restaurant.backend.security.JwtTokenizer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class AnnouncementRoleAccessTest implements TestData {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtTokenizer jwtTokenizer;
    @Autowired private SecurityProperties securityProperties;
    @Autowired private MessageRepository messageRepository;
    @Autowired private UserRepository userRepository;

    @BeforeEach
    void resetAnnouncements() {
        messageRepository.deleteAll();
    }

    private MockHttpServletRequestBuilder asWaiter(MockHttpServletRequestBuilder request) {
        return request.header(securityProperties.getAuthHeader(),
            jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES));
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(securityProperties.getAuthHeader(),
            jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES));
    }

    private Message existingAnnouncement() {
        return messageRepository.saveAndFlush(Message.MessageBuilder.aMessage()
            .withTitle("Service briefing")
            .withSummary("Daily briefing")
            .withText("The kitchen briefing starts at 11:00.")
            .withPublishedAt(LocalDateTime.of(2099, 5, 1, 10, 0))
            .build());
    }

    private String validAnnouncementJson() {
        return "{\"title\":\"Staff briefing\",\"summary\":\"Daily notes\",\"text\":\"Notes for staff\"}";
    }

    @Test
    void waiterCanListPublishedAnnouncements() throws Exception {
        Message announcement = existingAnnouncement();

        mockMvc.perform(asWaiter(get(MESSAGE_BASE_URI)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].id").value(announcement.getId()))
            .andExpect(jsonPath("$[0].title").value("Service briefing"))
            .andExpect(jsonPath("$[0].text").doesNotExist());
    }

    @Test
    void waiterCanOpenAnnouncementDetails() throws Exception {
        Message announcement = existingAnnouncement();

        mockMvc.perform(asWaiter(get(MESSAGE_BASE_URI + "/" + announcement.getId())))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.text").value("The kitchen briefing starts at 11:00."));
    }

    @Test
    void waiterCannotPublishAnnouncementsEvenUsingApiDirectly() throws Exception {
        mockMvc.perform(asWaiter(post(MESSAGE_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validAnnouncementJson())))
            .andExpect(status().isForbidden());

        assertEquals(0L, messageRepository.count());
    }

    @Test
    void administratorCanContinuePublishingAnnouncements() throws Exception {
        mockMvc.perform(asAdmin(post(MESSAGE_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validAnnouncementJson())))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.title").value("Staff briefing"));

        assertEquals(1L, messageRepository.count());
    }

    @Test
    void anonymousClientsCannotReadOrPublishAnnouncements() throws Exception {
        Message announcement = existingAnnouncement();

        mockMvc.perform(get(MESSAGE_BASE_URI)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(MESSAGE_BASE_URI + "/" + announcement.getId()))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post(MESSAGE_BASE_URI)
                .contentType(MediaType.APPLICATION_JSON)
                .content(validAnnouncementJson()))
            .andExpect(status().isUnauthorized());

        assertEquals(1L, messageRepository.count());
    }

    @Test
    void blockedWaiterCannotReadAnnouncementsWithPreviouslyIssuedToken() throws Exception {
        String issuedToken = jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES);
        ApplicationUser waiter = userRepository.getUserByEmail(DEFAULT_USER);
        waiter.setBlocked(true);
        userRepository.saveAndFlush(waiter);

        mockMvc.perform(get(MESSAGE_BASE_URI)
                .header(securityProperties.getAuthHeader(), issuedToken))
            .andExpect(status().isUnauthorized());
    }
}
