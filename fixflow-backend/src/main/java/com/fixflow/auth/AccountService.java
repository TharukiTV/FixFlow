package com.fixflow.auth;

import java.util.Locale;
import java.util.List;
import java.sql.Types;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService implements UserDetailsService {
    private final JdbcClient jdbc;
    private final PasswordEncoder encoder;
    public AccountService(JdbcClient jdbc, PasswordEncoder encoder) {
        this.jdbc = jdbc; this.encoder = encoder;
        
    }
    public record Profile(String email, String name, String role) {}
    public record AuthProfile(String id, String displayName, String email, List<String> roles,
                              String name, String role) {}
    public static class OidcAccountException extends RuntimeException {
        public OidcAccountException(String message) { super(message); }
    }
    public static String normalize(String email) { return email.strip().toLowerCase(Locale.ROOT); }
    @Override
    public UserDetails loadUserByUsername(String email) {
        return jdbc.sql("SELECT * FROM app_users WHERE email = :email")
            .param("email", normalize(email))
            .query((row, index) -> {
                return passwordUser(row.getString("email"), row.getString("password_hash"),
                    row.getString("role"));
            })
            .optional().orElseThrow(() -> new UsernameNotFoundException("Invalid credentials"));
    }
    static UserDetails passwordUser(String email, String passwordHash, String role) {
        var user = User.withUsername(email)
            .password(passwordHash == null ? "{noop}disabled" : passwordHash)
            .roles(role);
        if (passwordHash == null) user.disabled(true);
        return user.build();
    }
    public Profile profile(String email) {
        return jdbc.sql("SELECT email, name, role FROM app_users WHERE email = :email")
            .param("email", email).query((row, index) -> new Profile(row.getString("email"), row.getString("name"), row.getString("role"))).single();
    }
    public AuthProfile authProfile(String email) {
        return jdbc.sql("""
            SELECT COALESCE(external_subject, email) AS id, email, name, role
            FROM app_users WHERE email = :email
            """).param("email", email).query((row, index) -> {
                String role = row.getString("role");
                return new AuthProfile(row.getString("id"), row.getString("name"), row.getString("email"),
                    List.of(role), row.getString("name"), role);
            }).single();
    }
    public java.util.List<Profile> technicians() {
        return jdbc.sql("SELECT email, name, role FROM app_users WHERE role = 'TECHNICIAN' ORDER BY name, email")
            .query((row, index) -> new Profile(row.getString("email"), row.getString("name"), row.getString("role"))).list();
    }
    public void register(String email, String name, String password) {
        jdbc.sql("INSERT INTO app_users (email, name, password_hash) VALUES (:email, :name, :password)")
            .param("email", normalize(email)).param("name", name.strip())
            .param("password", encoder.encode(password)).update();
    }

    @Transactional
    public String synchronizeOidcAccount(String subject, String email, boolean emailVerified,
                                         String name, String role) {
        if (subject == null || subject.isBlank() || subject.length() > 255
                || email == null || email.isBlank() || email.length() > 254 || !email.contains("@")) {
            throw new OidcAccountException("The identity provider did not return a usable subject and email.");
        }
        String normalizedEmail = normalize(email);
        String displayName = name == null || name.isBlank() ? normalizedEmail : name.strip();
        if (displayName.length() > 100) {
            throw new OidcAccountException("The identity provider returned a display name that is too long.");
        }

        var linkedAccount = jdbc.sql("SELECT email FROM app_users WHERE external_subject = :subject")
            .param("subject", subject)
            .query(String.class).optional();
        if (linkedAccount.isPresent()) {
            jdbc.sql("UPDATE app_users SET name = :name, role = :role WHERE external_subject = :subject")
                .param("name", displayName).param("role", role).param("subject", subject).update();
            return linkedAccount.get();
        }

        var emailAccount = jdbc.sql("""
            SELECT email, external_subject FROM app_users WHERE email = :email
            """).param("email", normalizedEmail)
            .query((row, index) -> new ExistingOidcAccount(
                row.getString("email"), row.getString("external_subject"))).optional();
        if (emailAccount.isPresent()) {
            ExistingOidcAccount existing = emailAccount.get();
            if (!emailVerified) {
                throw new OidcAccountException(
                    "A verified email is required to link this existing account. Contact an administrator.");
            }
            if (existing.externalSubject() != null) {
                throw new OidcAccountException(
                    "This email is already linked to another identity. Contact an administrator.");
            }
            jdbc.sql("""
                UPDATE app_users SET external_subject = :subject, name = :name, role = :role
                WHERE email = :email AND external_subject IS NULL
                """).param("subject", subject).param("name", displayName).param("role", role)
                .param("email", existing.email()).update();
            return existing.email();
        }

        jdbc.sql("""
            INSERT INTO app_users (email, name, password_hash, role, external_subject)
            VALUES (:email, :name, :password, :role, :subject)
            """).param("email", normalizedEmail).param("name", displayName)
            .param("password", null, Types.VARCHAR).param("role", role).param("subject", subject).update();
        return normalizedEmail;
    }

    private record ExistingOidcAccount(String email, String externalSubject) {}
}
