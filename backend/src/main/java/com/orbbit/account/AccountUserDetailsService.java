package com.orbbit.account;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
public class AccountUserDetailsService implements UserDetailsService {
    private final UserProfileRepository profileRepository;

    public AccountUserDetailsService(UserProfileRepository profileRepository) {
        this.profileRepository = profileRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) {
        String normalizedUsername = username.toLowerCase(Locale.ROOT);
        UserProfileEntity profile = profileRepository.findByUsername(normalizedUsername)
                .orElseThrow(() -> new UsernameNotFoundException("Account not found."));
        return User.withUsername(profile.getUsername())
                .password(profile.getPasswordHash())
                .roles("USER")
                .build();
    }
}
