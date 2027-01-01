package com.orbbit.account;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.security.Principal;

@RestController
@RequestMapping("/api/profiles")
public class UserProfileController {
    private final UserProfileService profileService;

    public UserProfileController(UserProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping("/{username}")
    public PublicProfile getPublicProfile(@PathVariable String username) {
        return profileService.getPublicProfile(username);
    }

    @PatchMapping("/me")
    public ResponseEntity<PublicProfile> updateProfile(@Valid @RequestBody ProfileUpdateRequest request,
                                                       Principal principal) {
        return ResponseEntity.ok(
                profileService.updateProfile(principal.getName(), request.displayName(), request.bio())
        );
    }

    public record ProfileUpdateRequest(
            @NotBlank @Size(max = 32) String displayName,
            @Size(max = 240) String bio
    ) {
    }
}
