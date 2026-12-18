package com.fixflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

class OidcFailureHandlerTest {
    @Test
    void redirectsWithKnownShortCodeWithoutExceptionText() throws Exception {
        var handler = SecurityConfig.oidcFailureHandler("http://localhost:5173");
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var exception = new OAuth2AuthenticationException(
            new OAuth2Error("no_role_assigned"), "sensitive provider details");

        handler.onAuthenticationFailure(request, response, exception);

        assertThat(response.getRedirectedUrl())
            .isEqualTo("http://localhost:5173?authError=no_role_assigned");
        assertThat(response.getRedirectedUrl()).doesNotContain("sensitive");
    }

    @Test
    void redirectsUnknownFailuresWithGenericCode() throws Exception {
        var handler = SecurityConfig.oidcFailureHandler("http://localhost:5173");
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();

        handler.onAuthenticationFailure(request, response,
            new BadCredentialsException("provider details"));

        assertThat(response.getRedirectedUrl())
            .isEqualTo("http://localhost:5173?authError=login_failed");
        assertThat(response.getRedirectedUrl()).doesNotContain("provider");
    }

    @Test
    void mapsAccountLinkFailureWithoutExposingExceptionMessage() throws Exception {
        var handler = SecurityConfig.oidcFailureHandler("http://localhost:5173");
        var request = new MockHttpServletRequest();
        var response = new MockHttpServletResponse();
        var exception = new OAuth2AuthenticationException(
            new OAuth2Error("account_link_required"), "private account details");

        handler.onAuthenticationFailure(request, response, exception);

        assertThat(response.getRedirectedUrl())
            .isEqualTo("http://localhost:5173?authError=account_link_required");
        assertThat(response.getRedirectedUrl()).doesNotContain("private");
    }

    @Test
    void passwordFailureResponseIsIdenticalForWrongPasswordAndDisabledAccount() throws Exception {
        var handler = SecurityConfig.passwordFailureHandler();
        var wrongPasswordResponse = passwordFailureResponse(handler, new BadCredentialsException("wrong"));
        var disabledAccountResponse = passwordFailureResponse(handler, new DisabledException("disabled"));

        assertThat(disabledAccountResponse.getStatus()).isEqualTo(wrongPasswordResponse.getStatus()).isEqualTo(401);
        assertThat(disabledAccountResponse.getContentAsString())
            .isEqualTo(wrongPasswordResponse.getContentAsString())
            .isEmpty();
    }

    private static MockHttpServletResponse passwordFailureResponse(
            org.springframework.security.web.authentication.AuthenticationFailureHandler handler,
            AuthenticationException exception) throws Exception {
        var response = new MockHttpServletResponse();
        handler.onAuthenticationFailure(new MockHttpServletRequest(), response, exception);
        return response;
    }
}
