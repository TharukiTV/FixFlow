package com.fixflow.auth;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.util.UriComponentsBuilder;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.util.List;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return PasswordEncoderFactories.createDelegatingPasswordEncoder(); }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${fixflow.auth.frontend-url:http://localhost:5173}") String frontendUrl) {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(frontendUrl));
        cors.setAllowedMethods(List.of("GET", "POST", "PATCH", "OPTIONS"));
        cors.setAllowedHeaders(List.of("Content-Type", "X-CSRF-TOKEN"));
        cors.setAllowCredentials(true);
        cors.setMaxAge(3600L);
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, AsgardeoOidcUserService oidcUserService,
                                 @Value("${fixflow.auth.frontend-url:http://localhost:5173}") String frontendUrl) throws Exception {
        return http
            .cors(Customizer.withDefaults())
            .csrf(Customizer.withDefaults())
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/api/auth/csrf", "/api/auth/register", "/api/auth/login", "/", "/index.html",
                    "/oauth2/**", "/login/oauth2/**").permitAll()
                .anyRequest().authenticated())
            .requestCache(cache -> cache.disable())
            .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, exception) -> response.setStatus(401)))
            .formLogin(login -> login.loginProcessingUrl("/api/auth/login")
                .successHandler((request, response, authentication) -> response.setStatus(204))
                .failureHandler(passwordFailureHandler()))
            .oauth2Login(login -> login
                .userInfoEndpoint(userInfo -> userInfo.oidcUserService(oidcUserService))
                .successHandler((request, response, authentication) -> response.sendRedirect(frontendUrl))
                .failureHandler(oidcFailureHandler(frontendUrl)))
            .logout(logout -> logout.logoutUrl("/api/auth/logout")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)))
            .build();
    }

    static AuthenticationFailureHandler passwordFailureHandler() {
        return (request, response, exception) -> response.setStatus(401);
    }

    static AuthenticationFailureHandler oidcFailureHandler(String frontendUrl) {
        return (request, response, exception) -> response.sendRedirect(
            UriComponentsBuilder.fromUriString(frontendUrl)
                .queryParam("authError", failureCode(exception))
                .build().encode().toUriString());
    }

    private static String failureCode(AuthenticationException exception) {
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof OAuth2AuthenticationException oauth2
                    && "no_role_assigned".equals(oauth2.getError().getErrorCode())) {
                return "no_role_assigned";
            }
            if (cause instanceof OAuth2AuthenticationException oauth2
                    && "account_link_required".equals(oauth2.getError().getErrorCode())) {
                return "account_link_required";
            }
        }
        return "login_failed";
    }
}
