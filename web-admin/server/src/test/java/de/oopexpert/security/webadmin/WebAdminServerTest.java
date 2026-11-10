package de.oopexpert.security.webadmin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.LinkedHashMap;
import java.util.Map;

class WebAdminServerTest {
    private WebAdminServer server;
    private final Map<String, String> cookies = new LinkedHashMap<>();
    private HttpClient client;
    private String origin;
    private String csrf;

    @BeforeEach
    void startServer() throws Exception {
        server = new WebAdminServer(0, "first-password-123", false);
        server.start();
        origin = "http://127.0.0.1:" + server.port();
        cookies.clear();
        client = HttpClient.newHttpClient();
        HttpResponse<String> bootstrap = send("GET", "/api/v1/auth/bootstrap", null, null);
        csrf = extract(bootstrap.body(), "csrfToken");
        assertTrue(csrf.matches("[A-Za-z0-9_-]{40,}"), bootstrap.body());
    }

    @AfterEach
    void stopServer() { server.stop(); }

    @Test
    void rejectsMutationWithoutOriginOrCsrfAndProtectedReadWithoutSession() throws Exception {
        HttpResponse<String> missingOrigin = client.send(HttpRequest.newBuilder(uri("/api/v1/auth/login"))
                .header("Content-Type", "application/json").header("X-CSRF-Token", csrf)
                .POST(HttpRequest.BodyPublishers.ofString("{\"username\":\"security_admin\",\"password\":\"first-password-123\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, missingOrigin.statusCode());
        assertEquals(401, send("GET", "/api/v1/users", null, null).statusCode());
        assertFalse(send("GET", "/api/v1/users", null, null).body().contains("security_admin"));
    }

    @Test
    void loginAndProtectedReadUseRealUseCasesWithoutReturningAuthToken() throws Exception {
        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\"}", csrf);
        assertEquals(200, login.statusCode(), login.body());
        assertTrue(login.headers().firstValue("Set-Cookie").orElseThrow().contains("HttpOnly"));
        assertFalse(login.body().contains("WEB_ADMIN_SESSION"));
        assertTrue(login.body().contains("security_admin"));
        assertTrue(login.body().contains("\"userId\":1"), login.body());
        assertTrue(cookies.containsKey("WEB_ADMIN_SESSION"), cookies.toString());
        csrf = extract(login.body(), "csrfToken");

        HttpResponse<String> usersBeforePasswordChange = send("GET", "/api/v1/users", null, null);
        assertEquals(403, usersBeforePasswordChange.statusCode(), usersBeforePasswordChange.body());
        assertTrue(usersBeforePasswordChange.body().contains("PASSWORD_CHANGE_REQUIRED"), usersBeforePasswordChange.body());

        HttpResponse<String> changed = send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"first-password-123\",\"newPassword\":\"new-password-123\"}", csrf);
        assertEquals(204, changed.statusCode(), changed.body());
        HttpResponse<String> users = send("GET", "/api/v1/users", null, null);
        assertEquals(200, users.statusCode(), users.body());
    }

    @Test
    void auditHistoryRequiresAnAdminAndPaginatesPublishedEvents() throws Exception {
        assertEquals(401, send("GET", "/api/v1/audit-events", null, null).statusCode());
        loginAndChangePassword();
        assertEquals(201, send("POST", "/api/v1/groups", "{\"name\":\"Audit fixture\"}", csrf).statusCode());

        HttpResponse<String> events = send("GET", "/api/v1/audit-events", null, null);

        assertEquals(200, events.statusCode(), events.body());
        assertTrue(events.body().contains("\"items\":"), events.body());
        assertTrue(events.body().contains("\"nextCursor\":"), events.body());
        assertTrue(events.body().contains("Gruppe erstellen"), events.body());
        assertFalse(events.body().contains("\"target\":\"User#"), events.body());
        assertEquals(400, send("GET", "/api/v1/audit-events?cursor=invalid", null, null).statusCode());
        assertEquals(400, send("GET", "/api/v1/audit-events?unknown=1", null, null).statusCode());
    }

    @Test
    void auditHistoryDeniesAuthenticatedNonAdministrator() throws Exception {
        loginAndChangePassword();
        HttpResponse<String> user = send("POST", "/api/v1/users",
                "{\"username\":\"audit-reader\",\"password\":\"reader-password-123\"}", csrf);
        assertEquals(201, user.statusCode(), user.body());
        assertEquals(204, send("POST", "/api/v1/auth/logout", null, csrf).statusCode());
        csrf = extract(send("GET", "/api/v1/auth/bootstrap", null, null).body(), "csrfToken");
        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                "{\"username\":\"audit-reader\",\"password\":\"reader-password-123\"}", csrf);
        assertEquals(200, login.statusCode(), login.body());

        HttpResponse<String> response = send("GET", "/api/v1/audit-events", null, null);

        assertEquals(403, response.statusCode(), response.body());
        assertTrue(response.body().contains("ACCESS_DENIED"), response.body());
    }

    @Test
    void seedAdminMustChangeInitialPasswordBeforeAnyProtectedAccess() throws Exception {
        HttpResponse<String> login = loginWithPassword("first-password-123");
        assertEquals(200, login.statusCode(), login.body());
        csrf = extract(login.body(), "csrfToken");

        HttpResponse<String> blocked = send("GET", "/api/v1/users/1", null, null);
        assertEquals(403, blocked.statusCode(), blocked.body());
        assertTrue(blocked.body().contains("\"code\":\"PASSWORD_CHANGE_REQUIRED\""), blocked.body());

        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"first-password-123\",\"newPassword\":\"new-password-123\"}", csrf).statusCode());
        assertEquals(200, send("GET", "/api/v1/users", null, null).statusCode());
    }

    @Test
    void repeatedPasswordChangesDoNotDuplicateTheDemoDocumentRights() throws Exception {
        loginAndChangePassword();
        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"new-password-123\",\"newPassword\":\"newer-password-123\"}", csrf).statusCode());

        HttpResponse<String> demoAuthorities = send("GET",
                "/api/v1/secured-object-types/demo.document/authorities", null, null);
        assertEquals(200, demoAuthorities.statusCode(), demoAuthorities.body());
        assertEquals(2, occurrences(demoAuthorities.body(), "\"authorityId\":"), demoAuthorities.body());
        HttpResponse<String> rights = send("GET", "/api/v1/rights", null, null);
        assertEquals(200, rights.statusCode(), rights.body());
        assertEquals(1, occurrences(rights.body(), "\"name\":\"DEMO_DOCUMENT_READ\""), rights.body());
        assertEquals(1, occurrences(rights.body(), "\"name\":\"DEMO_DOCUMENT_WRITE\""), rights.body());
    }

    @Test
    void updatingOwnPasswordAcceptsPercentAndOnlyTheNewPasswordAuthenticates() throws Exception {
        loginAndChangePassword();
        String passwordWithPercent = "Fixture-Percent%42";

        HttpResponse<String> updated = send("PUT", "/api/v1/users/1",
                "{\"username\":\"security_admin\",\"newPassword\":\"" + passwordWithPercent + "\"}", csrf);

        assertEquals(200, updated.statusCode(), "Das Benutzerkonto sollte aktualisiert werden.");
        assertFalse(updated.body().contains(passwordWithPercent), "Das Passwort darf nicht in der Antwort erscheinen.");
        assertEquals(401, loginWithPassword("new-password-123").statusCode());
        HttpResponse<String> loginWithNewPassword = loginWithPassword(passwordWithPercent);
        assertEquals(200, loginWithNewPassword.statusCode(), loginWithNewPassword.body());
        assertFalse(loginWithNewPassword.body().contains(passwordWithPercent));
    }

    @Test
    void acceptsEmptyBodiesForMembershipObjectRemovalAndLogout() throws Exception {
        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\"}", csrf);
        csrf = extract(login.body(), "csrfToken");
        assertEquals(200, login.statusCode(), login.body());
        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"first-password-123\",\"newPassword\":\"new-password-123\"}", csrf).statusCode());

        HttpResponse<String> group = send("POST", "/api/v1/groups", "{\"name\":\"Reviewers\"}", csrf);
        assertEquals(201, group.statusCode(), group.body());
        long groupId = Long.parseLong(extractNumber(group.body(), "id"));
        assertEquals(204, send("PUT", "/api/v1/groups/" + groupId + "/members/USER/1", null, csrf).statusCode());
        assertEquals(204, send("DELETE", "/api/v1/groups/" + groupId + "/members/USER/1", null, csrf).statusCode());

        HttpResponse<String> right = send("POST", "/api/v1/rights", "{\"name\":\"Review\"}", csrf);
        HttpResponse<String> role = send("POST", "/api/v1/roles", "{\"name\":\"Reviewer\"}", csrf);
        assertEquals(201, right.statusCode(), right.body());
        assertEquals(201, role.statusCode(), role.body());
        long rightId = Long.parseLong(extractNumber(right.body(), "id"));
        long roleId = Long.parseLong(extractNumber(role.body(), "id"));
        assertEquals(204, send("PUT", "/api/v1/roles/" + roleId + "/authorities/RIGHT/" + rightId, null, csrf).statusCode());
        assertEquals(204, send("DELETE", "/api/v1/roles/" + roleId + "/authorities/RIGHT/" + rightId, null, csrf).statusCode());

        HttpResponse<String> user = send("POST", "/api/v1/users", "{\"username\":\"temporary\",\"password\":\"temporary-password\"}", csrf);
        assertEquals(201, user.statusCode(), user.body());
        long userId = Long.parseLong(extractNumber(user.body(), "id"));
        assertEquals(204, send("DELETE", "/api/v1/users/" + userId, null, csrf).statusCode());

        assertEquals(204, send("POST", "/api/v1/secured-objects", "{\"id\":1,\"typeId\":\"demo.document\"}", csrf).statusCode());
        assertEquals(204, send("DELETE", "/api/v1/secured-objects/demo.document/1", null, csrf).statusCode());
        assertEquals(204, send("POST", "/api/v1/auth/logout", null, csrf).statusCode());
    }

    @Test
    void securedObjectCatalogIncludesTheSecuritySystemRoot() throws Exception {
        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\"}", csrf);
        csrf = extract(login.body(), "csrfToken");
        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"first-password-123\",\"newPassword\":\"new-password-123\"}", csrf).statusCode());

        HttpResponse<String> catalog = send("GET", "/api/v1/secured-objects/catalog", null, null);
        assertEquals(200, catalog.statusCode(), catalog.body());
        assertTrue(catalog.body().contains("SecuritySystem"), catalog.body());
        assertTrue(catalog.body().contains("de.oopexpert.security.domain.model.SecuritySystem"), catalog.body());
    }

    @Test
    void freshAssemblyAllowsOnlyTheDeliberateDemoDocumentRightsAndKeepsRootAdmin() throws Exception {
        loginAndChangePassword();

        HttpResponse<String> demoAuthorities = send("GET",
                "/api/v1/secured-object-types/demo.document/authorities", null, null);
        assertEquals(200, demoAuthorities.statusCode(), demoAuthorities.body());
        assertTrue(demoAuthorities.body().contains("\"name\":\"DEMO_DOCUMENT_READ\""), demoAuthorities.body());
        assertTrue(demoAuthorities.body().contains("\"name\":\"DEMO_DOCUMENT_WRITE\""), demoAuthorities.body());
        assertTrue(demoAuthorities.body().contains("\"type\":\"RIGHT\""), demoAuthorities.body());
        assertFalse(demoAuthorities.body().contains("\"type\":\"ROLE\""), demoAuthorities.body());
        assertEquals(2, occurrences(demoAuthorities.body(), "\"authorityId\":"), demoAuthorities.body());

        HttpResponse<String> rootAuthorities = send("GET",
                "/api/v1/secured-object-types/de.oopexpert.security.domain.model.SecuritySystem/authorities", null, null);
        assertEquals(200, rootAuthorities.statusCode(), rootAuthorities.body());
        assertTrue(rootAuthorities.body().contains("\"name\":\"Security Administrator\""), rootAuthorities.body());
        assertFalse(rootAuthorities.body().contains("DEMO_DOCUMENT_"), rootAuthorities.body());
        assertEquals(1, occurrences(rootAuthorities.body(), "\"authorityId\":"), rootAuthorities.body());
    }

    @Test
    void allowedAuthoritiesEndpointReturnsSeedAndReplacesExactAuthorities() throws Exception {
        loginAndChangePassword();
        String rootType = "de.oopexpert.security.domain.model.SecuritySystem";

        HttpResponse<String> seeded = send("GET", "/api/v1/secured-object-types/" + rootType + "/authorities", null, null);
        assertEquals(200, seeded.statusCode(), seeded.body());
        assertTrue(seeded.body().contains("\"name\":\"Security Administrator\""), seeded.body());

        HttpResponse<String> right = send("POST", "/api/v1/rights", "{\"name\":\"TYPE_SCOPED_READ\"}", csrf);
        HttpResponse<String> role = send("POST", "/api/v1/roles", "{\"name\":\"Type Scoped Reader\"}", csrf);
        assertEquals(201, right.statusCode(), right.body());
        assertEquals(201, role.statusCode(), role.body());
        long rightId = Long.parseLong(extractNumber(right.body(), "id"));
        long roleId = Long.parseLong(extractNumber(role.body(), "id"));
        assertEquals(204, send("PUT", "/api/v1/roles/" + roleId + "/authorities/RIGHT/" + rightId, null, csrf).statusCode());

        HttpResponse<String> updated = send("PUT", "/api/v1/secured-object-types/" + rootType + "/authorities",
                "{\"authorityIds\":[{\"type\":\"ROLE\",\"value\":" + roleId + "}]}", csrf);
        assertEquals(204, updated.statusCode(), updated.body());

        HttpResponse<String> authorities = send("GET", "/api/v1/secured-object-types/" + rootType + "/authorities", null, null);
        assertEquals(200, authorities.statusCode(), authorities.body());
        assertTrue(authorities.body().contains("\"type\":\"ROLE\""), authorities.body());
        assertTrue(authorities.body().contains("\"value\":" + roleId), authorities.body());
        assertTrue(authorities.body().contains("Type Scoped Reader"), authorities.body());
        assertFalse(authorities.body().contains("\"type\":\"RIGHT\""), authorities.body());
        assertFalse(authorities.body().contains("Security Administrator"), authorities.body());
    }

    @Test
    void allowedAuthoritiesEndpointRejectsUnknownAuthorityWithoutLeakingDetails() throws Exception {
        loginAndChangePassword();
        String rootType = "de.oopexpert.security.domain.model.SecuritySystem";

        HttpResponse<String> response = send("PUT", "/api/v1/secured-object-types/" + rootType + "/authorities",
                "{\"authorityIds\":[{\"type\":\"RIGHT\",\"value\":900000000}]}", csrf);

        assertEquals(404, response.statusCode(), response.body());
        assertTrue(response.body().contains("NOT_FOUND"), response.body());
        assertFalse(response.body().contains("900000000"), response.body());
        assertFalse(response.body().contains("Exception"), response.body());
    }

    @Test
    void allowedAuthoritiesEndpointRequiresAuthenticationAndCsrfAndExactFields() throws Exception {
        String rootType = "de.oopexpert.security.domain.model.SecuritySystem";
        String route = "/api/v1/secured-object-types/" + rootType + "/authorities";
        assertEquals(401, send("GET", route, null, null).statusCode());

        loginAndChangePassword();
        assertEquals(403, send("PUT", route, "{\"authorityIds\":[]}", null).statusCode());
        HttpResponse<String> extraField = send("PUT", route,
                "{\"authorityIds\":[],\"extra\":true}", csrf);
        assertEquals(400, extraField.statusCode(), extraField.body());
        HttpResponse<String> malformedAuthority = send("PUT", route,
                "{\"authorityIds\":[{\"type\":\"RIGHT\",\"value\":1,\"extra\":true}]}", csrf);
        assertEquals(400, malformedAuthority.statusCode(), malformedAuthority.body());
    }

    @Test
    void resetUsesTheAuthenticatedAdminAndExposesCompletionStatus() throws Exception {
        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\"}", csrf);
        assertEquals(200, login.statusCode(), login.body());
        csrf = extract(login.body(), "csrfToken");
        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"first-password-123\",\"newPassword\":\"new-password-123\"}", csrf).statusCode());

        HttpResponse<String> reset = send("POST", "/api/v1/admin/reset", "{\"confirm\":true}", csrf);
        assertEquals(202, reset.statusCode(), reset.body());
        String operationId = extract(reset.body(), "operationId");
        assertTrue(operationId.matches("[A-Za-z0-9_-]{40,}"));
        assertTrue(reset.body().contains("\"status\":\"PENDING\""), reset.body());
    }

    @Test
    void completedResetRejectsBothPreviousPasswordsAndAcceptsEmittedInitialPassword() throws Exception {
        AtomicReference<String> emittedPassword = new AtomicReference<>();
        server.stop();
        server = new WebAdminServer(0, "first-password-123", false,
                audit -> de.oopexpert.security.bootstrap.SecurityAssembly.create(
                        new de.oopexpert.security.bootstrap.SecurityConfig("reset-initial-password-123", null), audit),
                emittedPassword::set, () -> true);
        server.start();
        origin = "http://127.0.0.1:" + server.port();
        cookies.clear();
        csrf = extract(send("GET", "/api/v1/auth/bootstrap", null, null).body(), "csrfToken");

        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\"}", csrf);
        assertEquals(200, login.statusCode(), login.body());
        csrf = extract(login.body(), "csrfToken");
        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"first-password-123\",\"newPassword\":\"changed-before-reset-123\"}", csrf).statusCode());
        assertEquals(201, send("POST", "/api/v1/groups", "{\"name\":\"Before reset\"}", csrf).statusCode());
        assertTrue(send("GET", "/api/v1/audit-events", null, null).body().contains("Gruppe erstellen"));

        HttpResponse<String> reset = send("POST", "/api/v1/admin/reset", "{\"confirm\":true}", csrf);
        assertEquals(202, reset.statusCode(), reset.body());
        String operationId = extract(reset.body(), "operationId");
        HttpResponse<String> status = null;
        for (int attempt = 0; attempt < 500; attempt++) {
            status = send("GET", "/api/v1/admin/reset/" + operationId, null, null);
            if (!status.body().contains("\"status\":\"PENDING\"")) break;
            Thread.sleep(10);
        }
        assertEquals(200, status.statusCode(), status.body());
        assertFalse(status.body().contains("\"status\":\"PENDING\""), "Reset muss innerhalb des Testzeitlimits enden.");
        assertTrue(status.body().contains("\"status\":\"COMPLETED\""), status.body());

        String resetPassword = emittedPassword.get();
        assertEquals("reset-initial-password-123", resetPassword);
        assertFalse(reset.body().contains(resetPassword));
        assertFalse(status.body().contains(resetPassword));
        assertEquals(401, loginWithPassword("first-password-123").statusCode());
        assertEquals(401, loginWithPassword("changed-before-reset-123").statusCode());
        HttpResponse<String> resetLogin = loginWithPassword(resetPassword);
        assertEquals(200, resetLogin.statusCode(), resetLogin.body());
        assertTrue(resetLogin.body().contains("security_admin"));
        assertFalse(resetLogin.body().contains(resetPassword));
        csrf = extract(resetLogin.body(), "csrfToken");
        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"" + resetPassword + "\",\"newPassword\":\"changed-after-reset-123\"}", csrf).statusCode());
        HttpResponse<String> resetHistory = send("GET", "/api/v1/audit-events", null, null);
        assertEquals(200, resetHistory.statusCode(), resetHistory.body());
        assertFalse(resetHistory.body().contains("Gruppe erstellen"), resetHistory.body());
        HttpResponse<String> resetDemoAuthorities = send("GET",
                "/api/v1/secured-object-types/demo.document/authorities", null, null);
        assertEquals(200, resetDemoAuthorities.statusCode(), resetDemoAuthorities.body());
        assertTrue(resetDemoAuthorities.body().contains("\"name\":\"DEMO_DOCUMENT_READ\""), resetDemoAuthorities.body());
        assertTrue(resetDemoAuthorities.body().contains("\"name\":\"DEMO_DOCUMENT_WRITE\""), resetDemoAuthorities.body());
        HttpResponse<String> resetRootAuthorities = send("GET",
                "/api/v1/secured-object-types/de.oopexpert.security.domain.model.SecuritySystem/authorities", null, null);
        assertEquals(200, resetRootAuthorities.statusCode(), resetRootAuthorities.body());
        assertTrue(resetRootAuthorities.body().contains("\"name\":\"Security Administrator\""), resetRootAuthorities.body());
        assertFalse(resetRootAuthorities.body().contains("DEMO_DOCUMENT_"), resetRootAuthorities.body());
    }

    @Test
    void currentAuthInAnotherTabKeepsEarlierCsrfValid() throws Exception {
        loginAndChangePassword();
        String tabACsrf = csrf;

        HttpResponse<String> current = send("GET", "/api/v1/auth/current", null, null);
        assertEquals(200, current.statusCode(), current.body());
        csrf = extract(current.body(), "csrfToken");
        assertFalse(tabACsrf.equals(csrf));

        HttpResponse<String> mutation = send("POST", "/api/v1/groups", "{\"name\":\"Tab A\"}", tabACsrf);
        assertEquals(201, mutation.statusCode(), mutation.body());
    }

    @Test
    void concurrentResetRequestGetsConflictWhileFirstResetIsPending() throws Exception {
        loginAndChangePassword();
        CountDownLatch outputStarted = new CountDownLatch(1);
        CountDownLatch allowOutput = new CountDownLatch(1);
        AtomicInteger factoryCalls = new AtomicInteger();
        server.stop();
        server = new WebAdminServer(0, "first-password-123", false, () -> {
            factoryCalls.incrementAndGet();
            return de.oopexpert.security.bootstrap.SecurityAssembly.create(
                    new de.oopexpert.security.bootstrap.SecurityConfig("fresh-password-123", null));
        }, password -> {
            outputStarted.countDown();
            try {
                if (!allowOutput.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("test timeout");
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(exception);
            }
        }, () -> true);
        server.start();
        origin = "http://127.0.0.1:" + server.port();
        cookies.clear();
        csrf = extract(send("GET", "/api/v1/auth/bootstrap", null, null).body(), "csrfToken");
        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\"}", csrf);
        csrf = extract(login.body(), "csrfToken");
        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"first-password-123\",\"newPassword\":\"new-password-123\"}", csrf).statusCode());

        HttpResponse<String> firstReset = send("POST", "/api/v1/admin/reset", "{\"confirm\":true}", csrf);
        assertEquals(202, firstReset.statusCode(), firstReset.body());
        assertTrue(outputStarted.await(5, TimeUnit.SECONDS));
        HttpResponse<String> secondReset = send("POST", "/api/v1/admin/reset", "{\"confirm\":true}", csrf);
        assertEquals(409, secondReset.statusCode(), secondReset.body());
        assertTrue(secondReset.body().contains("RESET_ALREADY_PENDING"));

        allowOutput.countDown();
        for (int attempt = 0; attempt < 100 && factoryCalls.get() == 0; attempt++) Thread.sleep(10);
        assertEquals(1, factoryCalls.get());
    }

    @Test
    void outputFailureKeepsOldSessionAndCsrfUsable() throws Exception {
        loginAndChangePassword();
        server.stop();
        server = new WebAdminServer(0, "first-password-123", false,
                () -> de.oopexpert.security.bootstrap.SecurityAssembly.create(
                        new de.oopexpert.security.bootstrap.SecurityConfig("fresh-password-123", null)),
                password -> { throw new IllegalStateException("output failed"); }, () -> true);
        server.start();
        origin = "http://127.0.0.1:" + server.port();
        cookies.clear();
        csrf = extract(send("GET", "/api/v1/auth/bootstrap", null, null).body(), "csrfToken");
        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\"}", csrf);
        csrf = extract(login.body(), "csrfToken");
        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"first-password-123\",\"newPassword\":\"new-password-123\"}", csrf).statusCode());

        HttpResponse<String> reset = send("POST", "/api/v1/admin/reset", "{\"confirm\":true}", csrf);
        assertEquals(202, reset.statusCode(), reset.body());
        String operationId = extract(reset.body(), "operationId");
        HttpResponse<String> status;
        do {
            Thread.sleep(10);
            status = send("GET", "/api/v1/admin/reset/" + operationId, null, null);
        } while (status.body().contains("PENDING"));
        assertTrue(status.body().contains("CREDENTIAL_OUTPUT_FAILED"), status.body());

        HttpResponse<String> current = send("GET", "/api/v1/auth/current", null, null);
        assertEquals(200, current.statusCode(), current.body());
        assertTrue(current.body().contains("security_admin"));
        assertEquals(201, send("POST", "/api/v1/groups", "{\"name\":\"Old Runtime\"}", csrf).statusCode());
    }

    private void loginAndChangePassword() throws Exception {
        HttpResponse<String> login = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\"}", csrf);
        assertEquals(200, login.statusCode(), login.body());
        csrf = extract(login.body(), "csrfToken");
        assertEquals(204, send("POST", "/api/v1/auth/password",
                "{\"oldPassword\":\"first-password-123\",\"newPassword\":\"new-password-123\"}", csrf).statusCode());
    }

    private HttpResponse<String> loginWithPassword(String password) throws Exception {
        csrf = extract(send("GET", "/api/v1/auth/bootstrap", null, null).body(), "csrfToken");
        return send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"" + password + "\"}", csrf);
    }

    @Test
    void rejectsUnknownFieldsAndInvalidBootstrapNonce() throws Exception {
        HttpResponse<String> wrongNonce = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\"}", "not-the-nonce");
        assertEquals(403, wrongNonce.statusCode());
        HttpResponse<String> unknown = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\",\"extra\":true}", csrf);
        assertEquals(403, unknown.statusCode());
        HttpResponse<String> freshBootstrap = send("GET", "/api/v1/auth/bootstrap", null, null);
        csrf = extract(freshBootstrap.body(), "csrfToken");
        HttpResponse<String> validNonceUnknownBody = send("POST", "/api/v1/auth/login",
                "{\"username\":\"security_admin\",\"password\":\"first-password-123\",\"extra\":true}", csrf);
        assertEquals(400, validNonceUnknownBody.statusCode());
        assertTrue(validNonceUnknownBody.body().contains("VALIDATION_FAILED"));
    }

    private HttpResponse<String> send(String method, String path, String body, String csrfHeader) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(uri(path));
        String cookieHeader = cookies.entrySet().stream().map(entry -> entry.getKey() + "=" + entry.getValue()).collect(java.util.stream.Collectors.joining("; "));
        if (!cookieHeader.isEmpty()) request.header("Cookie", cookieHeader);
        if (body != null) request.header("Content-Type", "application/json");
        if (!method.equals("GET")) request.header("Origin", origin);
        if (csrfHeader != null) request.header("X-CSRF-Token", csrfHeader);
        request.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        HttpResponse<String> response = client.send(request.build(), HttpResponse.BodyHandlers.ofString());
        for (String cookie : response.headers().allValues("Set-Cookie")) {
            String[] pair = cookie.split("[=;]", 3);
            if (pair.length >= 2) { if (pair[1].isEmpty()) cookies.remove(pair[0]); else cookies.put(pair[0], pair[1]); }
        }
        return response;
    }

    private URI uri(String path) { return URI.create(origin + path); }
    private int occurrences(String text, String value) { return (text.length() - text.replace(value, "").length()) / value.length(); }
    private String extract(String json, String key) { return json.replaceAll(".*\\\"" + key + "\\\":\\\"([^\\\"]+)\\\".*", "$1"); }
    private String extractNumber(String json, String key) { return json.replaceAll(".*\\\"" + key + "\\\":([0-9]+).*", "$1"); }
}
