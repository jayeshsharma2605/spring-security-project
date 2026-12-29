package com.example.jpa.user.account;

import com.example.jpa.auth.server.AuthServerUsers;
import com.example.jpa.common.exception.BadRequestException;
import org.springframework.stereotype.Service;

/**
 * Actions a logged-in user does on their own account.
 *
 * Since single sign-on, passwords live at auth-server, and only auth-server can check the CURRENT
 * password before setting a new one. So PUT /account/password answers with where to do it:
 * auth-server's "Change password" page (which also ends every session and token of the user).
 */
@Service
public class AccountService {

    private final AuthServerUsers authServerUsers;

    public AccountService(AuthServerUsers authServerUsers) {
        this.authServerUsers = authServerUsers;
    }

    public void changePassword(String username, ChangePasswordRequest dto) {
        throw new BadRequestException("Passwords are managed by the login server. Change yours at "
                + authServerUsers.accountPasswordUrl());
    }
}
