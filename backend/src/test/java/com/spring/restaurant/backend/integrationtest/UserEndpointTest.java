package com.spring.restaurant.backend.integrationtest;

import com.spring.restaurant.backend.basetest.TestData;
import com.spring.restaurant.backend.config.properties.SecurityProperties;
import com.spring.restaurant.backend.endpoint.dto.UserLoginDto;
import com.spring.restaurant.backend.endpoint.dto.ApplicationUserDto;
import com.spring.restaurant.backend.endpoint.dto.UserRegisterDto;
import com.spring.restaurant.backend.endpoint.mapper.UserMapper;
import com.spring.restaurant.backend.entity.ApplicationUser;
import com.spring.restaurant.backend.repository.UserRepository;
import com.spring.restaurant.backend.security.JwtTokenizer;
import com.spring.restaurant.backend.service.UserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultHandlers;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

import jakarta.xml.bind.ValidationException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

@ExtendWith(SpringExtension.class)
@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
class UserEndpointTest implements TestData {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private JwtTokenizer jwtTokenizer;

    @Autowired
    private SecurityProperties securityProperties;

    @Autowired
    private UserService userService;

    private final String endpoint = "/api/v1/users";

    private ApplicationUser user = ApplicationUser.ApplicationUserBuilder.aUser()
        .withAdmin(true)
        .withEmail(TEST_USER_EMAIL)
        .withFirstName(TEST_USER_FIRSTNAME)
        .withLastName(TEST_USER_LASTNAME)
        .withSsnr(TEST_USER_SSNR)
        .withPassword(TEST_USER_PASSWORD)
        .withBlocked(TEST_USER_BLOCKED)
        .buildApplicationUser();

    private UserLoginDto userLoginDto = UserLoginDto.UserLoginDtoBuilder.anUserLoginDto()
        .withEmail(TEST_USER_EMAIL)
        .withPassword(TEST_USER_PASSWORD)
        .withBlocked(TEST_USER_BLOCKED)
        .build();

    @BeforeEach
    public void beforeEach() {
        userRepository.deleteAll();
        user = ApplicationUser.ApplicationUserBuilder.aUser()
            .withAdmin(true)
            .withEmail(TEST_USER_EMAIL)
            .withFirstName(TEST_USER_FIRSTNAME)
            .withLastName(TEST_USER_LASTNAME)
            .withSsnr(TEST_USER_SSNR)
            .withPassword(TEST_USER_PASSWORD)
            .withBlocked(TEST_USER_BLOCKED)
            .buildApplicationUser();
    }




    /**
     * A request can pass JWT authorization just before another administrator
     * removes its acting account. The service must reject that stale identity
     * before it changes the remaining administrator.
     */
    @Test
    public void whenDeletedAdministratorActsWithStaleSecurityContext_thenRemainingAdminIsProtected() throws Exception {
        ApplicationUser otherAdmin = userRepository.saveAndFlush(user);
        ApplicationUser remainingAdmin = userRepository.getUserByEmail(ADMIN_USER);
        try {
            authenticateAs(ADMIN_USER);
            userService.deleteAsAdminUser(otherAdmin.getEmail(), ADMIN_USER);
            authenticateAs(otherAdmin.getEmail());

            assertThrows(ValidationException.class,
                () -> userService.deleteAsAdminUser(ADMIN_USER, otherAdmin.getEmail()));
            assertThrows(ValidationException.class,
                () -> userService.updateBlockedById(remainingAdmin.getId(), true));

            ApplicationUser demotion = new ApplicationUser();
            demotion.setId(remainingAdmin.getId());
            assertThrows(ValidationException.class, () -> userService.updateUser(demotion, false));

            ApplicationUser persisted = userRepository.findById(remainingAdmin.getId()).orElseThrow();
            assertTrue(persisted.getAdmin());
            assertTrue(!persisted.getBlocked());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    public void whenDemotedAdministratorActsWithStaleSecurityContext_thenRemainingAdminIsProtected() throws Exception {
        ApplicationUser otherAdmin = userRepository.saveAndFlush(user);
        ApplicationUser remainingAdmin = userRepository.getUserByEmail(ADMIN_USER);
        try {
            authenticateAs(ADMIN_USER);
            ApplicationUser demotion = new ApplicationUser();
            demotion.setId(otherAdmin.getId());
            userService.updateUser(demotion, false);

            authenticateAs(otherAdmin.getEmail());
            assertThrows(ValidationException.class,
                () -> userService.updateBlockedById(remainingAdmin.getId(), true));
            assertThrows(ValidationException.class,
                () -> userService.deleteAsAdminUser(ADMIN_USER, otherAdmin.getEmail()));

            assertTrue(userRepository.findById(remainingAdmin.getId()).orElseThrow().getAdmin());
            assertTrue(!userRepository.findById(remainingAdmin.getId()).orElseThrow().getBlocked());
            assertTrue(!userRepository.findById(otherAdmin.getId()).orElseThrow().getAdmin());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    /**
     * Two real JWT-authenticated requests attempt to delete each other.
     * Exactly one succeeds, and the final administrator is preserved.
     */
    @Test
    public void whenTwoAdministratorsDeleteEachOtherConcurrently_thenOneRemains() throws Exception {
        ApplicationUser otherAdmin = userRepository.saveAndFlush(user);
        String otherEmail = otherAdmin.getEmail();
        String adminToken = jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES);
        String otherToken = jwtTokenizer.getAuthToken(otherEmail, ADMIN_ROLES);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Integer> first = executor.submit(() -> {
                start.await();
                return mockMvc.perform(delete(endpoint + "/" + otherEmail)
                    .header(securityProperties.getAuthHeader(), adminToken))
                    .andReturn().getResponse().getStatus();
            });
            Future<Integer> second = executor.submit(() -> {
                start.await();
                return mockMvc.perform(delete(endpoint + "/" + ADMIN_USER)
                    .header(securityProperties.getAuthHeader(), otherToken))
                    .andReturn().getResponse().getStatus();
            });
            start.countDown();

            int firstStatus = first.get(30, TimeUnit.SECONDS);
            int secondStatus = second.get(30, TimeUnit.SECONDS);
            boolean validOutcome = (firstStatus == HttpStatus.OK.value()
                && (secondStatus == HttpStatus.UNAUTHORIZED.value() || secondStatus == HttpStatus.FORBIDDEN.value()))
                || (secondStatus == HttpStatus.OK.value()
                && (firstStatus == HttpStatus.UNAUTHORIZED.value() || firstStatus == HttpStatus.FORBIDDEN.value()));
            assertTrue(validOutcome,
                "Concurrent deletions should allow one success and reject the stale administrator: "
                    + firstStatus + ", " + secondStatus);

            long activeAdmins = userRepository.findAll().stream()
                .filter(account -> account.getAdmin() && !account.getBlocked()).count();
            assertEquals(1L, activeAdmins);
        } finally {
            executor.shutdownNow();
        }
    }

    private void authenticateAs(String email) {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(email, null,
                AuthorityUtils.createAuthorityList("ROLE_ADMIN", "ROLE_USER")));
    }

    @Test
    public void whenDeletingNonexistentAccount_thenNotFoundAndNoUsersRemoved() throws Exception {
        long initialCount = userRepository.count();

        MvcResult result = mockMvc.perform(delete(endpoint + "/missing@example.invalid")
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.NOT_FOUND.value(), result.getResponse().getStatus());
        assertEquals(initialCount, userRepository.count());
        assertTrue(userRepository.getUserByEmail(ADMIN_USER).getAdmin());
    }

    @Test
    public void whenDeleteRequestSpoofsActingUser_thenActualAdministratorCanDeleteTarget() throws Exception {
        MvcResult result = mockMvc.perform(delete(endpoint + "/" + DEFAULT_USER)
            .param("userPerformingAction", DEFAULT_USER)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), result.getResponse().getStatus());
        assertTrue(userRepository.getUserByEmail(DEFAULT_USER) == null);
    }

    @Test
    public void whenDeletingOwnAdministratorAccount_thenClientParameterCannotBypassProtection() throws Exception {
        MvcResult result = mockMvc.perform(delete(endpoint + "/" + ADMIN_USER)
            .param("userPerformingAction", DEFAULT_USER)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.FORBIDDEN.value(), result.getResponse().getStatus());
        assertTrue(userRepository.getUserByEmail(ADMIN_USER).getAdmin());
    }

    @Test
    public void givenPartialUpdateForOtherAdmin_whenUpdating_thenRoleIsPreserved() throws Exception {
        ApplicationUser target = userRepository.saveAndFlush(user);
        String payload = objectMapper.writeValueAsString(java.util.Map.of(
            "id", target.getId(), "firstName", "Updated"
        ));

        MvcResult result = mockMvc.perform(put(endpoint)
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), result.getResponse().getStatus());
        ApplicationUser persisted = userRepository.findById(target.getId()).orElseThrow();
        assertTrue(persisted.getAdmin());
        assertEquals("Updated", persisted.getFirstName());
        assertEquals(target.getLastName(), persisted.getLastName());
    }

    @Test
    public void givenPartialUpdateForOwnAdmin_whenUpdating_thenRoleIsPreserved() throws Exception {
        ApplicationUser administrator = userRepository.getUserByEmail(ADMIN_USER);
        String payload = objectMapper.writeValueAsString(java.util.Map.of(
            "id", administrator.getId(), "firstName", "Administrator"
        ));

        MvcResult result = mockMvc.perform(put(endpoint)
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), result.getResponse().getStatus());
        ApplicationUser persisted = userRepository.findById(administrator.getId()).orElseThrow();
        assertTrue(persisted.getAdmin());
        assertEquals("Administrator", persisted.getFirstName());
    }

    @Test
    public void givenExplicitAdminChangeForOwnAccount_whenUpdating_thenForbidden() throws Exception {
        ApplicationUser administrator = userRepository.getUserByEmail(ADMIN_USER);
        String payload = objectMapper.writeValueAsString(java.util.Map.of(
            "id", administrator.getId(), "admin", false
        ));

        MvcResult result = mockMvc.perform(put(endpoint)
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.FORBIDDEN.value(), result.getResponse().getStatus());
        assertTrue(userRepository.findById(administrator.getId()).orElseThrow().getAdmin());
    }

    @Test
    public void whenUpdatingWithoutUserId_thenBadRequestAndAccountsRemainUnchanged() throws Exception {
        ApplicationUser administrator = userRepository.getUserByEmail(ADMIN_USER);
        long initialCount = userRepository.count();
        String originalName = administrator.getFirstName();
        String payload = objectMapper.writeValueAsString(java.util.Map.of(
            "firstName", "Unexpected",
            "admin", false
        ));

        MvcResult result = mockMvc.perform(put(endpoint)
            .contentType(MediaType.APPLICATION_JSON)
            .content(payload)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.BAD_REQUEST.value(), result.getResponse().getStatus());
        assertEquals(initialCount, userRepository.count());
        ApplicationUser persisted = userRepository.findById(administrator.getId()).orElseThrow();
        assertTrue(persisted.getAdmin());
        assertEquals(originalName, persisted.getFirstName());
    }

    @Test
    public void givenPartialUpdateForMissingUser_whenUpdating_thenNotFound() throws Exception {
        ApplicationUserDto userDto = new ApplicationUserDto();
        userDto.setId(Long.MAX_VALUE);

        MvcResult result = mockMvc.perform(put(endpoint)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(userDto))
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.NOT_FOUND.value(), result.getResponse().getStatus());
    }

    @Test
    public void getAllUsers_thenPasswordsAreNotReturned() throws Exception {
        userRepository.save(user);

        MvcResult mvcResult = this.mockMvc.perform(get(endpoint)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andDo(print())
            .andReturn();

        assertEquals(HttpStatus.OK.value(), mvcResult.getResponse().getStatus());
        JsonNode users = objectMapper.readTree(mvcResult.getResponse().getContentAsString());
        assertTrue(users.isArray());
        for (JsonNode returnedUser : users) {
            assertTrue(returnedUser.get("password").isNull());
        }
    }

    @Test
    public void getListOfWaiters_thenEmptyList() throws Exception {
        userRepository.delete(userRepository.getUserByEmail(DEFAULT_USER));
        MvcResult mvcResult = this.mockMvc.perform(get(endpoint+"/waiters")
            .header(securityProperties.getAuthHeader(),jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();
        assertEquals(HttpStatus.NOT_FOUND.value(), response.getStatus());
    }

    @Test
    public void blockWithBlockedFalse_ShouldReturn1() throws Exception {
        userRepository.save(user);
        ApplicationUser savedUser = userRepository.getUserByEmail(TEST_USER_EMAIL);
        MockHttpServletRequestBuilder builder =
            MockMvcRequestBuilders.put(endpoint+"/changeUserBlockedValue/"+savedUser.getId())
            .header(securityProperties.getAuthHeader(),jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES))
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .characterEncoding("UTF-8")
            .content(savedUser.toJson());
        this.mockMvc.perform(builder)
            .andExpect(MockMvcResultMatchers.status().isOk())
            .andExpect(MockMvcResultMatchers.content()
            .string("1"))
            .andDo(MockMvcResultHandlers.print());
    }

    @Test
    public void blockWithBlockedFalse_ShouldThrowBadRequest() throws Exception {
        MockHttpServletRequestBuilder builder =
            MockMvcRequestBuilders.put(endpoint+"/changeUserBlockedValue/"+user.getId())
                .header(securityProperties.getAuthHeader(),jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES))
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .characterEncoding("UTF-8")
                .content("{\"test\": 1}");
        this.mockMvc.perform(builder)
            .andExpect(MockMvcResultMatchers.status().isBadRequest())
            .andDo(MockMvcResultHandlers.print());
    }

    @Test
    public void blockWithBlockedFalse_ShouldThrowNotFound() throws Exception {
        userRepository.save(user);
        ApplicationUser savedUser = userRepository.getUserByEmail(TEST_USER_EMAIL);
        savedUser.setId(-1L);
        MockHttpServletRequestBuilder builder =
            MockMvcRequestBuilders.put(endpoint+"/changeUserBlockedValue/"+savedUser.getId())
                .header(securityProperties.getAuthHeader(),jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES))
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .characterEncoding("UTF-8")
                .content(savedUser.toJson());
        this.mockMvc.perform(builder)
            .andExpect(MockMvcResultMatchers.status().isNotFound())
            .andDo(MockMvcResultHandlers.print());
    }

    @Test
    public void whenBlockingWithOnlyStatusProvided_thenUpdatesAccount() throws Exception {
        user.setAdmin(false);
        ApplicationUser savedUser = userRepository.saveAndFlush(user);

        MvcResult result = mockMvc.perform(put(endpoint + "/changeUserBlockedValue/" + savedUser.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"blocked\":true}")
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), result.getResponse().getStatus());
        assertTrue(userRepository.findById(savedUser.getId()).orElseThrow().getBlocked());
    }

    @Test
    public void whenBlockingWithoutStatus_thenBadRequestAndAccountUnchanged() throws Exception {
        ApplicationUser savedUser = userRepository.saveAndFlush(user);

        MvcResult result = mockMvc.perform(put(endpoint + "/changeUserBlockedValue/" + savedUser.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{}")
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.BAD_REQUEST.value(), result.getResponse().getStatus());
        assertTrue(!userRepository.findById(savedUser.getId()).orElseThrow().getBlocked());
    }

    @Test
    public void whenAdminAttemptsToBlockOwnAccount_thenForbiddenAndAccountUnchanged() throws Exception {
        ApplicationUser admin = userRepository.getUserByEmail(ADMIN_USER);

        MvcResult result = mockMvc.perform(put(endpoint + "/changeUserBlockedValue/" + admin.getId())
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"blocked\":true}")
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.FORBIDDEN.value(), result.getResponse().getStatus());
        assertTrue(!userRepository.findById(admin.getId()).orElseThrow().getBlocked());
    }

    @Test
    public void whenResetPasswordIsMissingBlankOrTooShort_thenBadRequestAndOriginalPasswordPreserved() throws Exception {
        user.setPassword("originalPassword");
        ApplicationUser savedUser = userRepository.saveAndFlush(user);

        for (String password : new String[]{null, "", "short", "        "}) {
            String body = password == null ? "{}"
                : objectMapper.writeValueAsString(java.util.Map.of("password", password));
            MvcResult result = mockMvc.perform(put(endpoint + "/" + savedUser.getId() + "/passwordReset")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
                .andReturn();

            assertEquals(HttpStatus.BAD_REQUEST.value(), result.getResponse().getStatus());
            assertEquals("originalPassword",
                userRepository.findById(savedUser.getId()).orElseThrow().getPassword());
        }
    }

    @Test
    public void whenResettingPasswordWithOnlyNewPassword_thenHashIsUpdated() throws Exception {
        user.setPassword("originalPassword");
        ApplicationUser savedUser = userRepository.saveAndFlush(user);

        MvcResult result = mockMvc.perform(put(endpoint + "/" + savedUser.getId() + "/passwordReset")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"password\":\"updatedPassword123\"}")
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.OK.value(), result.getResponse().getStatus());
        assertTrue(new BCryptPasswordEncoder().matches("updatedPassword123",
            userRepository.findById(savedUser.getId()).orElseThrow().getPassword()));
    }

    @Test
    public void givenExistingUserId_whenRegisteringNewUser_thenExistingAccountIsNotOverwritten() throws Exception {
        ApplicationUser existingAdmin = userRepository.getUserByEmail(ADMIN_USER);
        long numberOfAccountsBefore = userRepository.count();

        // Simulate a registration request containing a real persisted ID for
        // another user, while using otherwise valid new account details.
        UserRegisterDto newUser = userMapper.applicationUserToUserRegisterDto(user);
        newUser.setId(existingAdmin.getId());
        newUser.setAdmin(false);

        MvcResult result = mockMvc.perform(post(USER_BASE_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(newUser))
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andReturn();

        assertEquals(HttpStatus.CREATED.value(), result.getResponse().getStatus());
        assertEquals(numberOfAccountsBefore + 1, userRepository.count());

        ApplicationUser unchangedAdmin = userRepository.findById(existingAdmin.getId()).orElseThrow();
        assertEquals(ADMIN_USER, unchangedAdmin.getEmail());
        assertTrue(unchangedAdmin.getAdmin());
        assertEquals(existingAdmin.getSsnr(), unchangedAdmin.getSsnr());

        ApplicationUser registered = userRepository.getUserByEmail(TEST_USER_EMAIL);
        assertTrue(registered != null);
        assertTrue(!registered.getId().equals(existingAdmin.getId()));
    }

    @Test
    public void creatingUser_then201() throws Exception {

        UserRegisterDto userRegisterDto = userMapper.applicationUserToUserRegisterDto(user);
        String body = objectMapper.writeValueAsString(userRegisterDto);

        MvcResult mvcResult = this.mockMvc.perform(MockMvcRequestBuilders.post(USER_BASE_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andDo(print())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();
        assertEquals(HttpStatus.CREATED.value(), response.getStatus());
    }

    @Test
    public void creatingUserWithInvalidParams_then404() throws Exception {

        UserRegisterDto userRegisterDto = new UserRegisterDto();
        String body = objectMapper.writeValueAsString(userRegisterDto);

        MvcResult mvcResult = this.mockMvc.perform(MockMvcRequestBuilders.post(USER_BASE_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andDo(print())
            .andReturn();

        MockHttpServletResponse response = mvcResult.getResponse();
        assertEquals(HttpStatus.UNPROCESSABLE_ENTITY.value(), response.getStatus());
    }

    @Test
    public void givenNoOneLoggedIn_post_then401() throws Exception {

        MvcResult mvcResult = this.mockMvc.perform(MockMvcRequestBuilders.post(LOGIN_BASE_URI))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();
        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
    }

    @Test
    public void givenAdminLoggedIn_putUserPassword_then200() throws Exception {
        user.setPassword("oldPassword");
        userRepository.save(user);
        ApplicationUser savedUser = userRepository.getUserByEmail(user.getEmail());

        //construct dummy userRegisterDto to pass validation
        UserRegisterDto userRegisterDto = userMapper.applicationUserToUserRegisterDto(user);
        userRegisterDto.setPassword("newPassword");
        String body = objectMapper.writeValueAsString(userRegisterDto);

        MvcResult mvcResult = this.mockMvc.perform(put(USER_BASE_URI + "/" + savedUser.getId() + "/passwordReset")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();
        assertEquals(HttpStatus.OK.value(), response.getStatus());
    }

    @Test
    public void givenUserLoggedIn_putUserPassword_then403() throws Exception {
        user.setPassword("oldPassword");
        userRepository.save(user);
        ApplicationUser savedUser = userRepository.getUserByEmail(user.getEmail());
        Long userId = savedUser.getId();
        UserRegisterDto userRegisterDto = userMapper.applicationUserToUserRegisterDto(user);
        userRegisterDto.setPassword("newPassword");
        String body = objectMapper.writeValueAsString(userRegisterDto);

        MvcResult mvcResult = this.mockMvc.perform(put(USER_BASE_URI + "/" + userId + "/passwordReset")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(DEFAULT_USER, USER_ROLES)))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();
        assertEquals(HttpStatus.FORBIDDEN.value(), response.getStatus());
    }

    @Test
    public void givenAdminLoggedIn_whenPutPasswordByNonExistingId_then404() throws Exception {
        user.setPassword("oldPassword");
        userRepository.save(user);
        ApplicationUser savedUser = userRepository.getUserByEmail(user.getEmail());
        Long nonExistingUserId = savedUser.getId() + 111;

        //construct dummy userRegisterDto to pass validation
        UserRegisterDto userRegisterDto = userMapper.applicationUserToUserRegisterDto(user);
        userRegisterDto.setPassword("newPassword");
        String body = objectMapper.writeValueAsString(userRegisterDto);

        MvcResult mvcResult = this.mockMvc.perform(put(USER_BASE_URI + "/" + nonExistingUserId + "/passwordReset")
            .contentType(MediaType.APPLICATION_JSON)
            .content(body)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();
        assertEquals(HttpStatus.NOT_FOUND.value(), response.getStatus());
    }

    @Test
    public void whenPasswordChanged_loginWithOldPassword_then401() throws Exception {
        String oldPassword = "oldPassword";
        String newPassword = "newPassword";
        user.setPassword(oldPassword);
        userLoginDto.setPassword(user.getPassword());
        userRepository.save(user);
        ApplicationUser savedUser = userRepository.getUserByEmail(user.getEmail());

        String loginBody = objectMapper.writeValueAsString(userLoginDto);

        UserRegisterDto userRegisterDto = userMapper.applicationUserToUserRegisterDto(user);
        userRegisterDto.setPassword(newPassword);
        String changePwBody = objectMapper.writeValueAsString(userRegisterDto);

        this.mockMvc.perform(put(USER_BASE_URI + "/" + savedUser.getId() + "/passwordReset")
            .contentType(MediaType.APPLICATION_JSON)
            .content(changePwBody)
            .header(securityProperties.getAuthHeader(), jwtTokenizer.getAuthToken(ADMIN_USER, ADMIN_ROLES)));

        MvcResult mvcResult = this.mockMvc.perform(post(AUTHENTICATION_BASE_URI)
            .contentType(MediaType.APPLICATION_JSON)
            .content(loginBody))
            .andDo(print())
            .andReturn();
        MockHttpServletResponse response = mvcResult.getResponse();
        assertEquals(HttpStatus.UNAUTHORIZED.value(), response.getStatus());
    }
}