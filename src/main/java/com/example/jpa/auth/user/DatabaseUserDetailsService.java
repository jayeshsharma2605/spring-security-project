package com.example.jpa.auth.user;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/**
 * Spring Security calls loadUserByUsername() on every login (via DaoAuthenticationProvider).
 * It asks the DAO for the user; the provider then checks the password with the PasswordEncoder.
 */
@Service
public class DatabaseUserDetailsService implements UserDetailsService {

    private final SecurityUserDao securityUserDao;

    public DatabaseUserDetailsService(@Qualifier("postgres") SecurityUserDao securityUserDao) {
        this.securityUserDao = securityUserDao;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        return securityUserDao.selectSecurityUserByUsername(username)
                .orElseThrow(() ->
                        new UsernameNotFoundException(String.format("Username %s not found", username)));
    }
}
