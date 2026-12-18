package com.fixflow.auth;

import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

public final class OidcRoleMapper {
    private static final Set<String> RECOGNIZED_ROLES =
        Set.of("fixflow-user", "fixflow-admin", "fixflow-technician");

    public Optional<String> mapRole(Object claim) {
        var providerRoles = readRoles(claim);
        if (providerRoles.contains("fixflow-admin")) return Optional.of("ADMIN");
        if (providerRoles.contains("fixflow-technician")) return Optional.of("TECHNICIAN");
        if (providerRoles.contains("fixflow-user")) return Optional.of("USER");
        return Optional.empty();
    }

    private Set<String> readRoles(Object claim) {
        if (claim instanceof String role) return normalize(Set.of(role));
        if (claim instanceof Collection<?> roles) {
            return normalize(roles.stream().filter(String.class::isInstance)
                .map(String.class::cast).toList());
        }
        return Set.of();
    }

    private Set<String> normalize(Collection<String> roles) {
        return roles.stream()
            .map(role -> role.strip().toLowerCase(Locale.ROOT))
            .filter(RECOGNIZED_ROLES::contains)
            .collect(java.util.stream.Collectors.toUnmodifiableSet());
    }
}
