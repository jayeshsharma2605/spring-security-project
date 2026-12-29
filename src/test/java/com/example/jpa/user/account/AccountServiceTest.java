package com.example.jpa.user.account;

import com.example.jpa.auth.server.AuthServerUsers;
import com.example.jpa.common.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AccountServiceTest {

    @Test
    void passwordChangeIsSentToAuthServer() {
        AuthServerUsers authServer = mock(AuthServerUsers.class);
        when(authServer.accountPasswordUrl()).thenReturn("http://auth-server:9000/account/password");
        AccountService service = new AccountService(authServer);

        assertThatThrownBy(() -> service.changePassword("student1", null))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("http://auth-server:9000/account/password");
    }
}
