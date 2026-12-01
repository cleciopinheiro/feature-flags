package io.github.cleciopinheiro.featureflags;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** End-to-end through HTTP, security, JPA and a real PostgreSQL (Testcontainers). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class FeatureFlagsApiIntegrationTest {

    @Autowired
    MockMvc mvc;

    String adminToken;
    String viewerToken;
    String flagKey;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = login("admin", "admin");
        viewerToken = login("viewer", "viewer");
        flagKey = "flag-" + UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void fullLifecycle_createConfigureEvaluateAndAudit() throws Exception {
        // Create: disabled everywhere
        mvc.perform(asAdmin(post("/api/admin/flags")).content("""
                        {"key": "%s", "name": "New checkout", "description": "One-page checkout"}
                        """.formatted(flagKey)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.environments.development.enabled").value(false))
                .andExpect(jsonPath("$.environments.production.version").value(0));

        String sdkKey = apiKey("production");

        // Disabled flag evaluates to false
        mvc.perform(sdk(post("/api/v1/flags/" + flagKey + "/evaluate"), sdkKey).content("""
                        {"targetingKey": "user-1"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value(false))
                .andExpect(jsonPath("$.reason").value("DISABLED"));

        // Enable in production for Brazilian users only (rollout 0%)
        mvc.perform(asAdmin(put("/api/admin/flags/" + flagKey + "/environments/production")).content("""
                        {"enabled": true, "rolloutPercentage": 0, "version": 0,
                         "rules": [{"attribute": "country", "operator": "IN", "values": ["BR"]}]}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.rules[0].operator").value("IN"));

        // The change is visible right away (cache cleared on commit)
        mvc.perform(sdk(post("/api/v1/flags/" + flagKey + "/evaluate"), sdkKey).content("""
                        {"targetingKey": "user-1", "attributes": {"country": "BR"}}
                        """))
                .andExpect(jsonPath("$.value").value(true))
                .andExpect(jsonPath("$.reason").value("TARGETING_MATCH"))
                .andExpect(jsonPath("$.ruleIndex").value(0));

        mvc.perform(sdk(post("/api/v1/evaluate"), sdkKey).content("""
                        {"targetingKey": "user-1", "attributes": {"country": "AR"}}
                        """))
                .andExpect(jsonPath("$.environment").value("production"))
                .andExpect(jsonPath("$.flags['%s'].value".formatted(flagKey)).value(false))
                .andExpect(jsonPath("$.flags['%s'].reason".formatted(flagKey)).value("PERCENTAGE_ROLLOUT"));

        // Other environments are untouched
        mvc.perform(sdk(post("/api/v1/flags/" + flagKey + "/evaluate"), apiKey("development")).content("""
                        {"targetingKey": "user-1", "attributes": {"country": "BR"}}
                        """))
                .andExpect(jsonPath("$.value").value(false));

        // Every change is audited, with who did it
        mvc.perform(asAdmin(get("/api/admin/audit").param("flagKey", flagKey)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].action").value("CONFIG_UPDATED"))
                .andExpect(jsonPath("$.content[0].actor").value("admin"))
                .andExpect(jsonPath("$.content[0].environmentKey").value("production"))
                .andExpect(jsonPath("$.content[0].details.before.enabled").value(false))
                .andExpect(jsonPath("$.content[0].details.after.enabled").value(true))
                .andExpect(jsonPath("$.content[1].action").value("FLAG_CREATED"));
    }

    @Test
    void staleVersionIsRejectedWithConflict() throws Exception {
        createFlag();
        String update = """
                {"enabled": true, "rolloutPercentage": 100, "rules": [], "version": 0}
                """;

        mvc.perform(asAdmin(put("/api/admin/flags/" + flagKey + "/environments/staging")).content(update))
                .andExpect(status().isOk());
        mvc.perform(asAdmin(put("/api/admin/flags/" + flagKey + "/environments/staging")).content(update))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Conflict"));
    }

    @Test
    void archivedFlagsEvaluateAsNotFound() throws Exception {
        createFlag();
        mvc.perform(asAdmin(put("/api/admin/flags/" + flagKey + "/environments/staging")).content("""
                        {"enabled": true, "rolloutPercentage": 100, "rules": [], "version": 0}
                        """))
                .andExpect(status().isOk());

        mvc.perform(asAdmin(post("/api/admin/flags/" + flagKey + "/archive")))
                .andExpect(jsonPath("$.archived").value(true));

        mvc.perform(sdk(post("/api/v1/flags/" + flagKey + "/evaluate"), apiKey("staging")))
                .andExpect(jsonPath("$.value").value(false))
                .andExpect(jsonPath("$.reason").value("FLAG_NOT_FOUND"));
    }

    @Test
    void duplicateKeyIsRejected() throws Exception {
        createFlag();
        mvc.perform(asAdmin(post("/api/admin/flags")).content("""
                        {"key": "%s", "name": "Again"}
                        """.formatted(flagKey)))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidRequestsReturnProblemDetails() throws Exception {
        mvc.perform(asAdmin(post("/api/admin/flags")).content("""
                        {"key": "Not A Valid Key!", "name": ""}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        createFlag();
        mvc.perform(asAdmin(put("/api/admin/flags/" + flagKey + "/environments/production")).content("""
                        {"enabled": true, "rolloutPercentage": 150, "rules": [], "version": 0}
                        """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void viewerCanReadButNotWrite() throws Exception {
        createFlag();

        mvc.perform(get("/api/admin/flags").header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].key", hasItem(flagKey)));

        mvc.perform(put("/api/admin/flags/" + flagKey + "/environments/production")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"enabled": true, "rolloutPercentage": 100, "rules": [], "version": 0}
                                """))
                .andExpect(status().isForbidden());

        // Viewers do not see full SDK keys
        mvc.perform(get("/api/admin/environments").header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken))
                .andExpect(jsonPath("$[0].apiKey", startsWith("sdk-")))
                .andExpect(jsonPath("$[0].apiKey").value(org.hamcrest.Matchers.endsWith("…")));
    }

    @Test
    void securityRejectsMissingOrWrongCredentials() throws Exception {
        mvc.perform(get("/api/admin/flags")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/flags").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/evaluate")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/evaluate").header("X-API-Key", "wrong")).andExpect(status().isUnauthorized());
        // An admin JWT is not an SDK key
        mvc.perform(post("/api/v1/evaluate").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"username": "admin", "password": "wrong"}
                        """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void rotatedKeyReplacesTheOldOne() throws Exception {
        String oldKey = apiKey("development");
        mvc.perform(sdk(post("/api/v1/evaluate"), oldKey)).andExpect(status().isOk());

        String body = mvc.perform(asAdmin(post("/api/admin/environments/development/rotate-key")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String newKey = JsonPath.read(body, "$.apiKey");

        assertThat(newKey).isNotEqualTo(oldKey).startsWith("sdk-dev-");
        mvc.perform(sdk(post("/api/v1/evaluate"), oldKey)).andExpect(status().isUnauthorized());
        mvc.perform(sdk(post("/api/v1/evaluate"), newKey)).andExpect(status().isOk());
    }

    @Test
    void openApiDocumentIsPublished() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Feature Flags API"));
    }

    // --- helpers ------------------------------------------------------------------

    private void createFlag() throws Exception {
        mvc.perform(asAdmin(post("/api/admin/flags")).content("""
                        {"key": "%s", "name": "Test flag"}
                        """.formatted(flagKey)))
                .andExpect(status().isCreated());
    }

    private String login(String username, String password) throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                        {"username": "%s", "password": "%s"}
                        """.formatted(username, password)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private String apiKey(String environment) throws Exception {
        String body = mvc.perform(asAdmin(get("/api/admin/environments")))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.<java.util.List<String>>read(body, "$[?(@.key == '%s')].apiKey".formatted(environment)).get(0);
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private static MockHttpServletRequestBuilder sdk(MockHttpServletRequestBuilder request, String apiKey) {
        return request.header("X-API-Key", apiKey).contentType(MediaType.APPLICATION_JSON);
    }
}
