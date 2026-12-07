package com.spring.restaurant.backend.service.impl;

import com.spring.restaurant.backend.entity.ApplicationUser;
import com.spring.restaurant.backend.exception.BlockedUserException;
import com.spring.restaurant.backend.exception.NotFoundException;
import com.spring.restaurant.backend.exception.UserExistException;
import com.spring.restaurant.backend.repository.UserRepository;
import com.spring.restaurant.backend.service.UserService;
import com.spring.restaurant.backend.validation.UserValidator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.xml.bind.ValidationException;
import java.lang.invoke.MethodHandles;
import java.util.List;
import java.util.Optional;

@Service
public class CustomUserDetailService implements UserService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MethodHandles.lookup().lookupClass());
    private final UserRepository userRepository;
    private final UserValidator userValidator;

    @Autowired
    public CustomUserDetailService(UserRepository userRepository, UserValidator userValidator) {
        this.userRepository = userRepository;
        this.userValidator = userValidator;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        LOGGER.debug("Load all user by email");
        try {
            ApplicationUser applicationUser = findApplicationUserByEmail(email);
            if(applicationUser.getBlocked()){
                throw new BlockedUserException("You have been blocked by an admin!");
            }
            List<GrantedAuthority> grantedAuthorities;
            if (applicationUser.getAdmin())
                grantedAuthorities = AuthorityUtils.createAuthorityList("ROLE_ADMIN", "ROLE_USER");
            else
                grantedAuthorities = AuthorityUtils.createAuthorityList("ROLE_USER");

            return new User(applicationUser.getEmail(), applicationUser.getPassword(), grantedAuthorities);
        } catch (NotFoundException | BlockedUserException e) {
            throw new UsernameNotFoundException(e.getMessage(), e);
        }
    }

    @Override
    public ApplicationUser findApplicationUserByEmail(String email) {
        LOGGER.debug("Find application user by email");
        ApplicationUser applicationUser = userRepository.getUserByEmail(email);
        if (applicationUser != null) return applicationUser;
        throw new NotFoundException("Could not find the requested user.");
    }

    @Override
    public List<ApplicationUser> getAllWaiters() {
        LOGGER.debug("Get all waiters");
        List<ApplicationUser> applicationUsers = userRepository.getAllByAdminFalse();
        if (applicationUsers != null && applicationUsers.size() > 0) return applicationUsers;
        throw new NotFoundException("There are no waiters saved in the database!");
    }

    @Override
    public void registerNewUser(ApplicationUser user)throws ValidationException {
        LOGGER.debug("Create new user");
        userValidator.validateRegistration(user);
        PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(10);
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        ApplicationUser existedUserWithEmail = userRepository.getUserByEmail(user.getEmail());
        String resultMessage = " cannot be used to register because it's already exists!";
        if (existedUserWithEmail != null){
            LOGGER.warn("User registration rejected because the email is already registered");
            throw new UserExistException("This Email: " + user.getEmail() + resultMessage);
        }
        ApplicationUser existedUserWithSsnr = userRepository.getUserBySsnr(user.getSsnr());
        if (existedUserWithSsnr != null){
            LOGGER.warn("User registration rejected because the social security number is already registered");
            throw new UserExistException("This Social Security Number: " + user.getSsnr() + resultMessage);
        }else {
            try {
                // Registration creates a new account. Never let a client-supplied
                // persistence ID make Spring Data merge an existing account.
                user.setId(null);
                userRepository.save(user);
            } catch (DataIntegrityViolationException e){
                LOGGER.warn("User registration failed due to a database constraint violation");
                throw new UserExistException(e);
            }
        }

    }

    @Override
    public List<ApplicationUser> getAllUsers() {
        LOGGER.debug("Get all users");
        return userRepository.findAll();
    }

    @Override
    public int updatePassword(Long id, String password) {
        if (password == null || password.isBlank() || password.length() < 8) {
            throw new IllegalArgumentException("Password must contain at least 8 nonblank characters.");
        }
        Optional<ApplicationUser> user = userRepository.findById(id);
        if (user.isPresent()) {
            LOGGER.debug("Change the password of a user with the id {}", id);
            PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(10);
            String encoded = passwordEncoder.encode(password);
            return userRepository.updateUserPasswordById(id, encoded);
        } else {
            throw new NotFoundException("Could not find user with the id {}" + id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int updateBlockedById(Long id, Boolean blocked) throws ValidationException {
        if (blocked == null) {
            throw new IllegalArgumentException("Blocked status must be provided.");
        }
        LOGGER.debug("Changes the blocked value of a user with the id {} to {}", id, blocked);
        List<ApplicationUser> lockedAdministrators = userRepository.lockAdministrators();
        String actingAdministrator = requireActiveAdministrator(lockedAdministrators);
        ApplicationUser user = findApplicationUserById(id);
        if (actingAdministrator.equals(user.getEmail())) {
            throw new ValidationException("You can not block yourself.");
        }
        if (blocked) {
            preserveActiveAdministrator(lockedAdministrators, user);
        }
        int edited = userRepository.updateBlockedById(id, blocked);
        if (edited == 1) return edited;
        throw new NotFoundException("There is no user with the id " + id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ApplicationUser deleteAsAdminUser(String userToDelete, String adminPerforming) throws NotFoundException, ValidationException {
        LOGGER.debug("Delete user account");
        List<ApplicationUser> lockedAdministrators = userRepository.lockAdministrators();
        String actingAdministrator = requireActiveAdministrator(lockedAdministrators);
        if (!actingAdministrator.equals(adminPerforming)) {
            throw new ValidationException("The acting administrator does not match the authenticated account.");
        }
        if (actingAdministrator.equals(userToDelete)) {
            throw new ValidationException("You can not delete yourself.");
        }

        ApplicationUser user = userRepository.getUserByEmail(userToDelete);
        if (user == null) {
            throw new NotFoundException();
        }
        preserveActiveAdministrator(lockedAdministrators, user);
        userRepository.delete(user);
        return user;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateUser(ApplicationUser user, Boolean requestedAdmin) throws ValidationException {
        if (user == null || user.getId() == null) {
            throw new ValidationException("A user ID is required.");
        }

        Long id = user.getId();
        LOGGER.debug("Update user with id: {}", id);
        List<ApplicationUser> lockedAdministrators = userRepository.lockAdministrators();
        String actingAdministrator = requireActiveAdministrator(lockedAdministrators);
        ApplicationUser existingUser = userRepository.findById(id)
            .orElseThrow(() -> new NotFoundException("User with id " + id + " does not exist."));

        // An omitted admin field is a partial profile update, not a demotion.
        boolean effectiveAdmin = requestedAdmin == null ? existingUser.getAdmin() : requestedAdmin;
        if (actingAdministrator.equals(existingUser.getEmail()) && effectiveAdmin != existingUser.getAdmin()) {
            throw new ValidationException("You can not change your own admin status.");
        }
        if (!effectiveAdmin) {
            preserveActiveAdministrator(lockedAdministrators, existingUser);
        }

        if (user.getFirstName() == null || user.getFirstName().isEmpty()) {
            user.setFirstName(existingUser.getFirstName());
        }
        if (user.getLastName() == null || user.getLastName().isEmpty()) {
            user.setLastName(existingUser.getLastName());
        }
        if (user.getSsnr() == null) {
            user.setSsnr(existingUser.getSsnr());
        }

        userRepository.updateUser(id, user.getFirstName(), user.getLastName(), user.getSsnr(), effectiveAdmin);
    }

    /**
     * Revalidate the actor inside the transaction, after administrator rows
     * have been locked. A token accepted before a concurrent role change or
     * deletion cannot be used to change another administrator afterwards.
     */
    private String requireActiveAdministrator(List<ApplicationUser> lockedAdministrators)
        throws ValidationException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new ValidationException("An active administrator is required.");
        }
        String email = authentication.getName();
        boolean currentAdministrator = lockedAdministrators.stream()
            .anyMatch(admin -> email.equals(admin.getEmail()) && !admin.getBlocked());
        if (!currentAdministrator) {
            throw new ValidationException("The acting administrator is no longer active.");
        }
        return email;
    }

    /**
     * Reject actions that would remove the last usable administrator.
     * The caller must hold the administrator locks for this count to be stable.
     */
    private void preserveActiveAdministrator(List<ApplicationUser> lockedAdministrators,
                                              ApplicationUser target) throws ValidationException {
        if (target.getAdmin() && !target.getBlocked()
            && lockedAdministrators.stream().filter(admin -> !admin.getBlocked()).count() <= 1) {
            throw new ValidationException("The last active administrator must be preserved.");
        }
    }

    @Override
    public ApplicationUser findApplicationUserById(Long id) {
        LOGGER.debug("Find user with id {}", id);
        ApplicationUser applicationUser = userRepository.findById(id).orElse(null);
        if (applicationUser != null) {
            return applicationUser;
        }
        else throw new NotFoundException(String.format("Could not find user with id %s", id));
    }

    @Override
    public void deleteAllUsers() {
        LOGGER.debug("Delete all users");
        userRepository.deleteAll();
    }
}
