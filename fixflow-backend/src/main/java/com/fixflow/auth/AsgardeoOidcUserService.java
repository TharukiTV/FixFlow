package com.fixflow.auth;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Service;

@Service
public class AsgardeoOidcUserService
        implements org.springframework.security.oauth2.client.userinfo.OAuth2UserService<OidcUserRequest, OidcUser> {
    private static final Logger logger = LoggerFactory.getLogger(AsgardeoOidcUserService.class);
    private final OidcUserService delegate = new OidcUserService();
    private final AccountService accounts;
    private final OidcRoleMapper roleMapper = new OidcRoleMapper();
    private final String roleClaimName;

    public AsgardeoOidcUserService(AccountService accounts,
                                   @Value("${fixflow.auth.role-claim:roles}") String roleClaimName) {
        this.accounts = accounts;
        this.roleClaimName = roleClaimName;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
        OidcUser providerUser = delegate.loadUser(request);
        Map<String, Object> claims = providerUser.getClaims();
        Object rawRoles = claims.get(roleClaimName);
        logger.debug("OIDC claim names: {}; {} claim value: {}",
            claims.keySet(), roleClaimName, rawRoles);

        String role = roleMapper.mapRole(rawRoles).orElseThrow(() ->
            new OAuth2AuthenticationException(
                new OAuth2Error("no_role_assigned"),
                "No role assigned. Contact an administrator."));

        String email = stringClaim(claims, "email");
        String subject = providerUser.getSubject();
        String name = stringClaim(claims, "name");
        if (name == null || name.isBlank()) name = email;
        boolean emailVerified = Boolean.TRUE.equals(claims.get("email_verified"))
            || "true".equalsIgnoreCase(String.valueOf(claims.get("email_verified")));

        final String localEmail;
        try {
            localEmail = accounts.synchronizeOidcAccount(subject, email, emailVerified, name, role);
        } catch (AccountService.OidcAccountException exception) {
            throw new OAuth2AuthenticationException(
                new OAuth2Error("account_link_required"), exception.getMessage(), exception);
        }

        List<GrantedAuthority> authorities = new ArrayList<>(providerUser.getAuthorities());
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
        return new LocalAccountOidcUser(providerUser, localEmail, authorities);
    }

    private static String stringClaim(Map<String, Object> claims, String name) {
        Object value = claims.get(name);
        return value instanceof String text ? text : null;
    }
}
