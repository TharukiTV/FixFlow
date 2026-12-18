package com.fixflow.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

class LocalAccountOidcUserTest {
    @Test
    void usesLocalEmailAsPrincipalName() {
        OidcUser providerUser = mock(OidcUser.class);
        when(providerUser.getName()).thenReturn("provider-subject");

        var user = new LocalAccountOidcUser(providerUser, "user@example.com",
            List.of(new SimpleGrantedAuthority("ROLE_USER")));

        assertThat(user.getName()).isEqualTo("user@example.com");
    }
}
