package com.fixflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;

class OidcRoleMapperTest {
    private final OidcRoleMapper mapper = new OidcRoleMapper();

    @Test
    void mapsEachProviderRole() {
        assertThat(mapper.mapRole("fixflow-user")).contains("USER");
        assertThat(mapper.mapRole("fixflow-admin")).contains("ADMIN");
        assertThat(mapper.mapRole("fixflow-technician")).contains("TECHNICIAN");
    }

    @Test
    void acceptsListClaimsAndAppliesRolePrecedence() {
        assertThat(mapper.mapRole(List.of("other", "fixflow-user", "fixflow-technician", "fixflow-admin")))
            .contains("ADMIN");
        assertThat(mapper.mapRole(List.of("other", "fixflow-user", "fixflow-technician")))
            .contains("TECHNICIAN");
    }

    @Test
    void ignoresUnknownValuesAndReturnsNoRoleForMissingOrUnrecognizedClaims() {
        assertThat(mapper.mapRole(null)).isEmpty();
        assertThat(mapper.mapRole("other-role")).isEmpty();
        assertThat(mapper.mapRole(List.of("other-role", 42))).isEmpty();
    }
}
