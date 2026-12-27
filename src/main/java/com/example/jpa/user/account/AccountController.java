package com.example.jpa.user.account;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    // Any logged-in user can change their OWN password (the username comes from the login, not the request)
    @PreAuthorize("isAuthenticated()")
    @PutMapping("/account/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@Valid @RequestBody ChangePasswordRequest dto, Authentication authentication) {
        accountService.changePassword(authentication.getName(), dto);
    }
}
