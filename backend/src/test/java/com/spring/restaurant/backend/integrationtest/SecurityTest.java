package com.spring.restaurant.backend.integrationtest;

import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.endpoint.dto.MessageInquiryDto;
import com.spring.restaurant.backend.endpoint.mapper.MessageMapper;
import com.spring.restaurant.backend.entity.Message;
import com.spring.restaurant.backend.entity.ApplicationUser;
import com.spring.restaurant.backend.repository.MessageRepository;
import com.spring.restaurant.backend.repository.UserRepository;
import com.spring.restaurant.backend.security.JwtTokenizer;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

/**
 * Security is a cross-cutting concern, however for the sake of simplicity it is tested against the message endpoint
 */
@ExtendWith(SpringExtension.class)
@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = "CORS_ALLOWED_ORIGINS=http://localhost:4200")
@AutoConfigureMockMvc
public class SecurityTest implements TestData {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MessageRepository messageRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MessageMapper messageMapper;

    @Autowired
    private JwtTokenizer jwtTokenizer;

    @Autowired
    private SecurityProperties securityProperties;

    private Message message = Message.MessageBuilder.aMessage()
        .withTitle(TEST_NEWS_TITLE)
        .withSummary(TEST_NEWS_SUMMARY)
        .withText(TEST_NEWS_TEXT)
        .withPublishedAt(TEST_NEWS_PUBLISHED_AT)
        .build();

    @BeforeEach
    public void beforeEach() {
        messageRepository.deleteAll();
        message = Message.MessageBuilder.aMessage()
            .withTitle(TEST_NEWS_TITLE)
            .withSummary(TEST_NEWS_SUMMARY)
            .withText(TEST_NEWS_TEXT)
            .withPublishedAt(TEST_NEWS_PUBLISHED_AT)
            .build();
    }

    @Test
    public void givenAdminLoggedIn_whenFindAll_then200() throws Exception {
        MvcResult mvcResult = this.mockMvc.perform(get(MESSAGE_BASE_URI)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();

        assertAll(
            () -> assertEquals(HttpStatus.OK.value(), response.getStatus()),
            () -> assertEquals(MediaType.APPLICATION_JSON_VALUE, response.getContentType())
        );
    }


    @Test
    public void givenBlockedUserWithPreviouslyIssuedToken_whenFindAll_then401() throws Exception {
        ApplicationUser waiter = userRepository.getUserByEmail(DEFAULT_USER);
        String previouslyIssuedToken = jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES);

        waiter.setBlocked(true);
        userRepository.saveAndFlush(waiter);

        MvcResult result = mockMvc.perform(get(MESSAGE_BASE_URI)
            .header(securityProperties.getAuthHeader(), previouslyIssuedToken))
            .andReturn();

        assertEquals(HttpStatus.UNAUTHORIZED.value(), result.getResponse().getStatus());
    }

    @Test
    public void givenNoOneLoggedIn_whenFindAll_then401() throws Exception {
        MvcResult mvcResult = this.mockMvc.perform(get(MESSAGE_BASE_URI))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();

        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
    }

    @Test
    public void givenAdminLoggedIn_whenPost_then201() throws Exception {
        MessageInquiryDto messageInquiryDto = messageMapper.messageToMessageInquiryDto(message);
        String body = objectMapper.writeValueAsString(messageInquiryDto);

        MvcResult mvcResult = this.mockMvc.perform(post(MESSAGE_BASE_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();

        assertEquals(HttpStatus.CREATED.value(), response.getStatus());
    }

    @Test
    public void givenNoOneLoggedIn_whenPost_then401() throws Exception {
        message.setPublishedAt(null);
        MessageInquiryDto messageInquiryDto = messageMapper.messageToMessageInquiryDto(message);
        String body = objectMapper.writeValueAsString(messageInquiryDto);

        MvcResult mvcResult = this.mockMvc.perform(post(MESSAGE_BASE_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();

        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
    }

    @Test
    public void givenUserLoggedIn_whenPost_then403() throws Exception {
        message.setPublishedAt(null);
        MessageInquiryDto messageInquiryDto = messageMapper.messageToMessageInquiryDto(message);
        String body = objectMapper.writeValueAsString(messageInquiryDto);

        MvcResult mvcResult = this.mockMvc.perform(post(MESSAGE_BASE_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES)))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();

        assertEquals(HttpStatus.FORBIDDEN.value(), response.getStatus());
    }
    @Test
    public void givenNoOneLoggedIn_whenAccessingWhitelistedPath_thenNot401() throws Exception {
        MvcResult mvcResult = this.mockMvc.perform(get("/"))
            .andDo(print())
            .andReturn();

        assertNotEquals(HttpStatus.UNAUTHORIZED.value(), mvcResult.getResponse().getStatus());
    }


    @Test
    public void givenBearerPrefixedToken_whenFindAll_then200() throws Exception {
        String token = securityProperties.getAuthTokenPrefix()
            + jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES);

        MvcResult mvcResult = this.mockMvc.perform(get(MESSAGE_BASE_URI)
            .header(securityProperties.getAuthHeader(), token))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), mvcResult.getResponse().getStatus());
    }


    @Test
    public void givenUnknownOrigin_whenCorsPreflight_thenForbidden() throws Exception {
        MvcResult result = mockMvc.perform(options(MESSAGE_BASE_URI)
            .header("Origin", "https://untrusted.example.invalid")
            .header("Access-Control-Request-Method", "GET"))
            .andReturn();

        assertEquals(HttpStatus.FORBIDDEN.value(), result.getResponse().getStatus());
    }

    @Test
    public void givenConfiguredOrigin_whenCorsPreflight_thenAllowed() throws Exception {
        MvcResult result = mockMvc.perform(options(MESSAGE_BASE_URI)
            .header("Origin", "http://localhost:4200")
            .header("Access-Control-Request-Method", "GET"))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), result.getResponse().getStatus());
        assertEquals("http://localhost:4200",
            result.getResponse().getHeader("Access-Control-Allow-Origin"));
    }

    @Test
    public void actualWaiterLoginCanReadMessagesButCannotReadAdminUsers() throws Exception {
        MvcResult login = mockMvc.perform(post(AUTHENTICATION_BASE_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(
                java.util.Map.of("email", DEFAULT_USER, "password", "integration-test-only"))))
            .andReturn();
        assertEquals(HttpStatus.OK.value(), login.getResponse().getStatus());
        String token = securityProperties.getAuthTokenPrefix() +
            login.getResponse().getContentAsString().trim();

        MvcResult allowed = mockMvc.perform(get(MESSAGE_BASE_URI)
            .header(securityProperties.getAuthHeader(), token))
            .andReturn();
        assertEquals(HttpStatus.OK.value(), allowed.getResponse().getStatus());

        MvcResult denied = mockMvc.perform(get(USER_BASE_URI)
            .header(securityProperties.getAuthHeader(), token))
            .andReturn();
        assertEquals(HttpStatus.FORBIDDEN.value(), denied.getResponse().getStatus());
    }

}
