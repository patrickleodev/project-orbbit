package com.orbbit.account;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class UserProfileServiceTest {
    private UserProfileRepository profileRepository;
    private BCryptPasswordEncoder passwordEncoder;
    private UserProfileService profileService;

    @BeforeEach
    void setUp() {
        profileRepository = mock(UserProfileRepository.class);
        passwordEncoder = new BCryptPasswordEncoder();
        profileService = new UserProfileService(profileRepository, passwordEncoder);
        when(profileRepository.saveAndFlush(any(UserProfileEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void registersNormalizedUsernameAndStoresOnlyPasswordHash() {
        when(profileRepository.existsByUsername("alice")).thenReturn(false);

        UserProfileEntity profile = profileService.register(" Alice ", "Alice Cooper", "aSecurePass123");

        assertEquals("alice", profile.getUsername());
        assertNotEquals("aSecurePass123", profile.getPasswordHash());
        assertTrue(passwordEncoder.matches("aSecurePass123", profile.getPasswordHash()));
    }

    @Test
    void rejectsReservedAndAlreadyTakenUsernames() {
        ResponseStatusException reserved = assertThrows(ResponseStatusException.class,
                () -> profileService.register("login", "Login", "aSecurePass123"));
        assertEquals(400, reserved.getStatusCode().value());
        assertThrows(ResponseStatusException.class,
                () -> profileService.register("rooms", "Rooms", "aSecurePass123"));

        when(profileRepository.existsByUsername("alice")).thenReturn(true);
        ResponseStatusException duplicate = assertThrows(ResponseStatusException.class,
                () -> profileService.register("alice", "Alice", "aSecurePass123"));
        assertEquals(409, duplicate.getStatusCode().value());
    }

    @Test
    void updatesDisplayNameAndBioWithinProfileLimits() {
        UserProfileEntity profile = new UserProfileEntity(
                "alice", "Alice", "", "password-hash", "#d87c54"
        );
        when(profileRepository.findByUsername("alice")).thenReturn(Optional.of(profile));
        when(profileRepository.save(any(UserProfileEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PublicProfile updated = profileService.updateProfile("alice", " Alice A. ", "  Studying design.  ");

        assertEquals("Alice A.", updated.displayName());
        assertEquals("Studying design.", updated.bio());
    }
}
