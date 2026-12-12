package com.spring.restaurant.backend.basetest;

import com.spring.restaurant.backend.entity.ApplicationUser;
import com.spring.restaurant.backend.repository.UserRepository;
import org.junit.jupiter.api.extension.BeforeTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/**
 * Creates real database accounts for endpoint tests that use signed JWTs.
 * Runs after each test's @BeforeEach cleanup and is only active in MockMvc
 * integration tests. Production authentication is never bypassed.
 */
public class AuthenticatedUsersExtension implements BeforeTestExecutionCallback {

    private static final String PASSWORD_HASH =
        new BCryptPasswordEncoder(4).encode("integration-test-only");

    @Override
    public void beforeTestExecution(ExtensionContext context) {
        if (!context.getRequiredTestClass().isAnnotationPresent(AutoConfigureMockMvc.class)) {
            return;
        }

        UserRepository users = SpringExtension.getApplicationContext(context).getBean(UserRepository.class);
        ensureAccount(users, TestData.ADMIN_USER, true, 791000001L);
        ensureAccount(users, TestData.DEFAULT_USER, false, 791000002L);
    }

    private void ensureAccount(UserRepository users, String email, boolean admin, Long ssnr) {
        ApplicationUser account = users.getUserByEmail(email);
        if (account == null) {
            account = ApplicationUser.ApplicationUserBuilder.aUser()
                .withEmail(email)
                .withPassword(PASSWORD_HASH)
                .withFirstName(admin ? "Admin" : "Waiter")
                .withLastName("Fixture")
                .withSsnr(ssnr)
                .withAdmin(admin)
                .withBlocked(false)
                .buildApplicationUser();
        } else {
            account.setAdmin(admin);
            account.setBlocked(false);
        }
        users.saveAndFlush(account);
    }
}
