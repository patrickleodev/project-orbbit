package com.orbbit.account;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

@Service
public class UserProfileService {
    private static final Set<String> RESERVED_USERNAMES = Set.of(
            "api", "assets", "feed", "login", "logout", "profile", "profiles", "register", "rooms", "settings"
    );
    private static final String[] AVATAR_COLORS = {
            "#d87c54", "#538d78", "#6278b9", "#b26b9c", "#c29743", "#4d91a3"
    };

    private final UserProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;

    public UserProfileService(UserProfileRepository profileRepository, PasswordEncoder passwordEncoder) {
        this.profileRepository = profileRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserProfileEntity register(String username, String displayName, String password) {
        String normalizedUsername = normalizeAndValidateUsername(username);
        if (RESERVED_USERNAMES.contains(normalizedUsername)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "That username is reserved.");
        }
        if (profileRepository.existsByUsername(normalizedUsername)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "That username is already taken.");
        }
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Password must be no more than 72 bytes.");
        }

        String safeDisplayName = displayName.trim();
        if (safeDisplayName.isEmpty() || safeDisplayName.length() > 32) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Display names must contain 1-32 characters.");
        }

        int colorIndex = Math.floorMod(normalizedUsername.hashCode(), AVATAR_COLORS.length);
        UserProfileEntity profile = new UserProfileEntity(
                normalizedUsername,
                safeDisplayName,
                "",
                passwordEncoder.encode(password),
                AVATAR_COLORS[colorIndex]
        );
        try {
            return profileRepository.saveAndFlush(profile);
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            if (profileRepository.existsByUsername(normalizedUsername)) {
                throw new ResponseStatusException(HttpStatus.CONFLICT, "That username is already taken.");
            }
            throw exception;
        }
    }

    @Transactional(readOnly = true)
    public PublicProfile getPublicProfile(String username) {
        String normalizedUsername = username.toLowerCase(Locale.ROOT);
        return profileRepository.findByUsername(normalizedUsername)
                .map(PublicProfile::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Profile not found."));
    }

    @Transactional(readOnly = true)
    public UserProfileEntity getAccount(String username) {
        return profileRepository.findByUsername(username.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
    }

    @Transactional
    public PublicProfile updateProfile(String username, String displayName, String bio) {
        UserProfileEntity profile = profileRepository.findByUsername(username.toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Account not found."));
        String safeDisplayName = displayName.trim();
        String safeBio = bio == null ? "" : bio.trim();
        if (safeDisplayName.isEmpty() || safeDisplayName.length() > 32) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Display names must contain 1-32 characters.");
        }
        if (safeBio.length() > 240) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bio must be no more than 240 characters.");
        }
        profile.updateProfile(safeDisplayName, safeBio);
        return PublicProfile.from(profileRepository.save(profile));
    }

    private String normalizeAndValidateUsername(String username) {
        String normalizedUsername = username.trim().toLowerCase(Locale.ROOT);
        if (!normalizedUsername.matches("[a-z0-9_]{3,24}")) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Usernames must contain 3-24 letters, numbers, or underscores."
            );
        }
        return normalizedUsername;
    }
}
