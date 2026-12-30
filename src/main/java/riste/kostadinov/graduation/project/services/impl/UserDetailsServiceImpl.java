package riste.kostadinov.graduation.project.services.impl;

import lombok.AllArgsConstructor;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import riste.kostadinov.graduation.project.domains.User;
import riste.kostadinov.graduation.project.repositories.UserRepository;

@Service
@AllArgsConstructor
public class UserDetailsServiceImpl {

    private final UserRepository repository;

    /** Signs in by email only: usernames are not unique. */
    public UserDetailsService userDetailsService() {
        return email -> repository.findByEmail(User.normalizeEmail(email))
                .orElseThrow(() -> new UsernameNotFoundException("401"));
    }
}
