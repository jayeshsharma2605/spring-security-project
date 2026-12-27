package com.example.jpa.auth.user;

import java.util.Optional;

/**
 * DAO (Data Access Object) for login users.
 * The rest of the app depends only on this interface, not on where users are stored.
 * Today the implementation reads PostgreSQL; it could be swapped (LDAP, another DB, a fake for tests)
 * without changing DatabaseUserDetailsService.
 */
public interface SecurityUserDao {

    Optional<SecurityUser> selectSecurityUserByUsername(String username);
}
