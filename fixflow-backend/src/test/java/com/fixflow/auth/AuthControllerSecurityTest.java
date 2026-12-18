package com.fixflow.auth;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AuthController.class)
@Import({SecurityConfig.class, AuthControllerSecurityTest.SecurityBeans.class})
class AuthControllerSecurityTest {
    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccountService accounts;

    @MockitoBean
    private AsgardeoOidcUserService oidcUserService;

    @Test
    void meReturnsUnauthorizedWithoutASession() throws Exception {
        mockMvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void passwordLoginAndRegistrationAreNoLongerPublicEndpoints() throws Exception {
        mockMvc.perform(post("/api/auth/login").with(csrf()))
            .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/auth/register").with(csrf()))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void meReturnsTheLocalOidcAccountProfile() throws Exception {
        when(accounts.authProfile("user@example.com")).thenReturn(
            new AccountService.AuthProfile("oidc-subject-123", "Test User", "user@example.com",
                java.util.List.of("USER"), "Test User", "USER"));

        mockMvc.perform(get("/api/auth/me").with(user("user@example.com")))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value("oidc-subject-123"))
            .andExpect(jsonPath("$.displayName").value("Test User"))
            .andExpect(jsonPath("$.email").value("user@example.com"))
            .andExpect(jsonPath("$.roles[0]").value("USER"));
    }

    @Test
    void allowsCredentialedCorsFromConfiguredFrontend() throws Exception {
        mockMvc.perform(options("/api/auth/me")
                .header("Origin", "http://localhost:5173")
                .header("Access-Control-Request-Method", "POST"))
            .andExpect(status().isOk())
            .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"))
            .andExpect(header().string("Access-Control-Allow-Credentials", "true"));
    }

    @TestConfiguration
    @EnableWebSecurity
    static class SecurityBeans {
        @Bean
        ClientRegistrationRepository clientRegistrationRepository() {
            return mock(ClientRegistrationRepository.class);
        }
    }
}
