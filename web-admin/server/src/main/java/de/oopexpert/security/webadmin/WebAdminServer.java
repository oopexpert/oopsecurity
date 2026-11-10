package de.oopexpert.security.webadmin;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import de.oopexpert.security.bootstrap.SecurityAssembly;
import de.oopexpert.security.bootstrap.SecurityConfig;
import de.oopexpert.security.domain.model.SecurityDefaults;
import de.oopexpert.security.domain.model.SecuritySystem;
import de.oopexpert.security.domain.model.SecuredObject;
import de.oopexpert.security.domain.model.ids.*;
import de.oopexpert.security.domain.model.exception.*;
import de.oopexpert.security.ports.inbound.SecurityUseCase;
import de.oopexpert.security.ports.inbound.command.*;
import de.oopexpert.security.ports.inbound.view.RightView;
import de.oopexpert.security.ports.outbound.AuditPort;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class WebAdminServer {
    private static final Logger LOGGER = Logger.getLogger(WebAdminServer.class.getName());
    private static final int LOGGED_STACK_FRAMES = 8;
    private static final String DEMO_DOCUMENT_TYPE = "demo.document";
    private static final String DEMO_READ_RIGHT = "DEMO_DOCUMENT_READ";
    private static final String DEMO_WRITE_RIGHT = "DEMO_DOCUMENT_WRITE";
    private static final String AUTH_COOKIE = "WEB_ADMIN_SESSION";
    private static final String BOOT_COOKIE = "WEB_ADMIN_BOOTSTRAP";
    private static final int BODY_LIMIT = 65536;
    private static final Set<String> ALLOWED_QUERY_FIELDS = Set.of("subjectType", "subjectId", "authorityType", "authorityId", "targetTypeId", "targetId", "objectType");
    private final RuntimeCoordinator runtime;
    private final Map<SecurityAssembly, AtomicBoolean> demoAuthoritiesConfigured = Collections.synchronizedMap(new WeakHashMap<>());
    private final HttpServer server;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Long> bootstrap = new ConcurrentHashMap<>();
    private final CsrfTokenStore sessionCsrf = new CsrfTokenStore();
    private final Map<String, Long> sessionExpiries = new ConcurrentHashMap<>();
    private final Map<String, String> resetStatus = new ConcurrentHashMap<>();
    private final Set<String> consumedResetStatus = ConcurrentHashMap.newKeySet();
    private final List<SecuredObject> catalog = List.of(new DemoObject(1, "demo.document"), new DemoObject(2, "demo.document"), new SecuritySystem());

    WebAdminServer(int port, String initialPassword, boolean requireConsole) throws IOException {
        this(port, initialPassword, requireConsole,
                (java.util.function.Supplier<SecurityAssembly>) null, null, null, null);
    }

    WebAdminServer(
            int port,
            String initialPassword,
            boolean requireConsole,
            java.util.function.Supplier<SecurityAssembly> resetRuntimeFactory,
            java.util.function.Consumer<String> initialPasswordOutput,
            java.util.function.BooleanSupplier consoleAvailable) throws IOException {
        this(port, initialPassword, requireConsole, resetRuntimeFactory, null, initialPasswordOutput, consoleAvailable);
    }

    WebAdminServer(
            int port,
            String initialPassword,
            boolean requireConsole,
            Function<AuditPort, SecurityAssembly> resetAssemblyFactory,
            java.util.function.Consumer<String> initialPasswordOutput,
            java.util.function.BooleanSupplier consoleAvailable) throws IOException {
        this(port, initialPassword, requireConsole, null, resetAssemblyFactory, initialPasswordOutput, consoleAvailable);
    }

    private WebAdminServer(
            int port,
            String initialPassword,
            boolean requireConsole,
            java.util.function.Supplier<SecurityAssembly> resetRuntimeFactory,
            Function<AuditPort, SecurityAssembly> resetAssemblyFactory,
            java.util.function.Consumer<String> initialPasswordOutput,
            java.util.function.BooleanSupplier consoleAvailable) throws IOException {
        AuditEventStore auditStore = new AuditEventStore();
        SecurityAssembly assembly = createAssembly(initialPassword, auditStore);
        if (resetAssemblyFactory != null) {
            runtime = new RuntimeCoordinator(new RuntimeCoordinator.RuntimeGeneration(assembly, auditStore),
                    () -> createGenerationFromFactory(resetAssemblyFactory), initialPasswordOutput, consoleAvailable);
        } else if (resetRuntimeFactory != null) {
            runtime = new RuntimeCoordinator(assembly, resetRuntimeFactory, initialPasswordOutput, consoleAvailable);
        } else {
            runtime = new RuntimeCoordinator(new RuntimeCoordinator.RuntimeGeneration(assembly, auditStore),
                    () -> createGeneration(null));
        }
        String initial = assembly.initialAdminPassword().orElseThrow();
        java.io.Console console = System.console();
        if (requireConsole && console == null) throw new IllegalStateException("Eine lokale Konsole ist fuer die einmalige Ausgabe des Initialpassworts erforderlich.");
        if (console != null) {
            try { console.printf("Web-Admin Initialzugang: Benutzername security_admin, Passwort %s%n", initial); }
            finally { initial = null; }
            if (console.writer().checkError()) throw new IllegalStateException("Die lokale Zugangsausgabe ist fehlgeschlagen.");
        }
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 32);
        server.setExecutor(new ThreadPoolExecutor(4, 8, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(64), runnable -> {
            Thread thread = new Thread(runnable, "web-admin-http");
            thread.setDaemon(true);
            return thread;
        }, new ThreadPoolExecutor.AbortPolicy()));
        server.createContext("/api/v1/", this::handle);
        server.createContext("/", this::staticFile);
    }

    public static void main(String[] args) throws Exception {
        int port = args.length == 0 ? 8080 : Integer.parseInt(args[0]);
        WebAdminServer app = new WebAdminServer(port, null, true);
        app.server.start();
        System.out.println("Web-Admin laeuft lokal unter http://127.0.0.1:" + app.server.getAddress().getPort());
    }

    void start() { server.start(); }
    int port() { return server.getAddress().getPort(); }
    void stop() { server.stop(0); }

    private void handle(HttpExchange exchange) throws IOException {
        String requestId = UUID.randomUUID().toString();
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Content-Security-Policy", "default-src 'self'; connect-src 'self'; style-src 'self' 'unsafe-inline'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'");
        if (!headersWithinLimits(exchange)) { fail(exchange, new WebException(431, "REQUEST_HEADERS_TOO_LARGE", "Anfrage abgelehnt."), requestId); return; }
        if (!exchange.getRemoteAddress().getAddress().isLoopbackAddress() || !validHost(exchange)) { fail(exchange, new WebException(403, "REQUEST_REJECTED", "Anfrage abgelehnt."), requestId); return; }
        String earlyPath = exchange.getRequestURI().getPath();
        if (earlyPath.equals("/api/v1/auth/current") && exchange.getRequestMethod().equals("GET")) { try { current(exchange); } catch (RuntimeException error) { fail(exchange, error, requestId); } finally { exchange.close(); } return; }
        if (earlyPath.equals("/api/v1/auth/bootstrap") && exchange.getRequestMethod().equals("GET")) { try { bootstrap(exchange); } catch (RuntimeException error) { fail(exchange, error, requestId); } finally { exchange.close(); } return; }
        boolean mutation = !exchange.getRequestMethod().equals("GET") && !exchange.getRequestMethod().equals("HEAD");
        try {
            if (mutation) validateOrigin(exchange);
            String path = exchange.getRequestURI().getPath().substring("/api/v1".length());
            if (path.startsWith("/admin/reset/")) { resetStatus(exchange, path); return; }
            if (path.equals("/auth/bootstrap") && exchange.getRequestMethod().equals("GET")) { bootstrap(exchange); return; }
            if (path.equals("/auth/login") && exchange.getRequestMethod().equals("POST")) { login(exchange); return; }
            if (path.equals("/auth/current") && exchange.getRequestMethod().equals("GET")) { current(exchange); return; }
            if (path.startsWith("/admin/reset")) { reset(exchange, path); return; }
            String token = cookie(exchange, AUTH_COOKIE);
            String csrfKey = token == null ? null : hash(token);
            if (mutation && !path.equals("/auth/login")) validateCsrf(exchange, csrfKey);
            if (path.equals("/auth/logout") && exchange.getRequestMethod().equals("POST")) { logout(exchange, token, csrfKey); return; }
            try (RuntimeCoordinator.Lease lease = runtime.acquire()) {
                SecurityUseCase useCase = lease.useCase;
                useCase.logout();
                bindSession(lease, token);
                try {
                    dispatch(exchange, path, lease);
                } finally {
                    try { useCase.logout(); } finally { lease.tokens.authenticate(null); }
                }
            }
        } catch (Throwable failure) {
            fail(exchange, failure, requestId);
        } finally {
            exchange.close();
        }
    }

    private SecurityAssembly createAssembly(String initialPassword, AuditPort audit) {
        SecurityConfig config = SecurityConfig.defaults().withBusinessObjectResolver(id -> catalog.stream()
                .filter(object -> object.getId() == id.id() && object.getTypeId().equals(id.typeId()))
                .map(object -> (SecuredObject) object).findFirst());
        if (initialPassword != null) config = config.withInitialAdminPassword(initialPassword);
        // The extra sink observes published events; it is not a commit-verified ledger.
        return SecurityAssembly.create(config, audit);
    }

    private RuntimeCoordinator.RuntimeGeneration createGeneration(String initialPassword) {
        AuditEventStore auditStore = new AuditEventStore();
        return new RuntimeCoordinator.RuntimeGeneration(createAssembly(initialPassword, auditStore), auditStore);
    }

    private RuntimeCoordinator.RuntimeGeneration createGenerationFromFactory(Function<AuditPort, SecurityAssembly> factory) {
        AuditEventStore auditStore = new AuditEventStore();
        return new RuntimeCoordinator.RuntimeGeneration(factory.apply(auditStore), auditStore);
    }

    /**
     * Configures the demo authorities once per assembly generation, directly after the seed admin
     * changed the initial password. The password change obligation of the library stays untouched.
     * Never throws: a failed configuration is logged without secrets and retried after the next
     * successful password change of the seed admin.
     */
    private void configureDemoAuthoritiesAfterAdminPasswordChange(RuntimeCoordinator.Lease lease) {
        AtomicBoolean configured = demoAuthoritiesConfigured.computeIfAbsent(lease.assembly, assembly -> new AtomicBoolean());
        if (!isSeedAdminSession(lease.useCase) || !configured.compareAndSet(false, true)) return;
        boolean success = false;
        try {
            applyDemoAuthorities(lease.useCase);
            success = true;
        } catch (RuntimeException failure) {
            LOGGER.log(Level.SEVERE, "Die Demo-Freigaben fuer demo.document konnten nicht gesetzt werden: {0}",
                    failure.getClass().getName());
        } finally {
            if (!success) configured.set(false);
        }
    }

    private boolean isSeedAdminSession(SecurityUseCase useCase) {
        return useCase.currentLogin().map(login -> SecurityDefaults.ADMIN_USERNAME.equals(login.username())).orElse(false);
    }

    private void applyDemoAuthorities(SecurityUseCase useCase) {
        Set<AuthorityId> authorities = Set.of(
                demoRight(useCase, DEMO_READ_RIGHT).authorityId(),
                demoRight(useCase, DEMO_WRITE_RIGHT).authorityId());
        useCase.setAllowedAuthorities(new SetAllowedAuthoritiesCommand(DEMO_DOCUMENT_TYPE, authorities));
    }

    private RightView demoRight(SecurityUseCase useCase, String name) {
        return useCase.getRights().stream().filter(right -> right.name().equals(name)).findFirst()
                .orElseGet(() -> useCase.createRight(new CreateRightCommand(name)));
    }

    private boolean headersWithinLimits(HttpExchange exchange) {
        if (exchange.getRequestHeaders().size() > 40) return false;
        int size = 0;
        for (var entry : exchange.getRequestHeaders().entrySet()) {
            size += entry.getKey().length();
            if (size > 32_768) return false;
            for (String value : entry.getValue()) {
                size += value.length();
                if (value.length() > 8_192 || size > 32_768) return false;
            }
        }
        return true;
    }

    private void staticFile(HttpExchange exchange) throws IOException {
        if (!exchange.getRemoteAddress().getAddress().isLoopbackAddress() || !validHost(exchange)) {
            respond(exchange, 403, "text/plain; charset=utf-8", "Anfrage abgelehnt.");
            exchange.close();
            return;
        }
        String path = exchange.getRequestURI().getPath();
        if (path.equals("/")) path = "/index.html";
        if (path.contains("..") || path.contains("\\")) { respond(exchange, 404, "text/plain; charset=utf-8", "Nicht gefunden"); return; }
        String resource = path.substring(1);
        try (var input = WebAdminServer.class.getClassLoader().getResourceAsStream(resource)) {
            if (input == null) { respond(exchange, 404, "text/plain; charset=utf-8", "Frontend-Build nicht gefunden. Bitte web-admin/frontend build ausfuehren."); return; }
            byte[] content = input.readNBytes(2_000_001);
            if (content.length > 2_000_000) { respond(exchange, 413, "text/plain; charset=utf-8", "Datei zu gross"); return; }
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
            exchange.getResponseHeaders().set("Content-Security-Policy", "default-src 'self'; connect-src 'self'; style-src 'self' 'unsafe-inline'; font-src 'self'; object-src 'none'; base-uri 'none'; frame-ancestors 'none'");
            String type = resource.endsWith(".js") ? "text/javascript; charset=utf-8" : resource.endsWith(".css") ? "text/css; charset=utf-8" : resource.endsWith(".svg") ? "image/svg+xml" : "text/html; charset=utf-8";
            exchange.getResponseHeaders().set("Content-Type", type);
            exchange.sendResponseHeaders(200, content.length);
            exchange.getResponseBody().write(content);
        } finally { exchange.close(); }
    }

    private void bootstrap(HttpExchange exchange) throws IOException {
        try (RuntimeCoordinator.Lease lease = runtime.acquire()) {
            lease.useCase.logout();
            lease.tokens.authenticate(null);
            try {
                String nonce = secret();
                pruneExpiredSessions();
                bootstrap.put(hash(nonce), System.currentTimeMillis() + 300_000);
                exchange.getResponseHeaders().add("Set-Cookie", BOOT_COOKIE + "=" + nonce + "; Path=/; SameSite=Strict; HttpOnly; Max-Age=300");
                json(exchange, 200, Map.of("csrfToken", nonce));
            } finally { try { lease.useCase.logout(); } finally { lease.tokens.authenticate(null); } }
        }
    }

    private void login(HttpExchange exchange) throws IOException {
        String nonce = cookie(exchange, BOOT_COOKIE);
        String oldToken = cookie(exchange, AUTH_COOKIE);
        consumeBootstrap(nonce, exchange.getRequestHeaders().getFirst("X-CSRF-Token"));
        Map<String, Object> body = body(exchange, Set.of("username", "password"));
        String username = string(body, "username");
        String password = string(body, "password");
        if (username.length() > 256 || password.length() > 1024) throw new WebException(401, "LOGIN_FAILED", "Benutzername oder Passwort ist ungueltig.");
        try (RuntimeCoordinator.Lease lease = runtime.acquire()) {
            SecurityUseCase useCase = lease.useCase;
            useCase.logout();
            try {
                Object login;
                try { login = useCase.login(new LoginCommand(username, password)); }
                catch (RuntimeException exception) { throw new WebException(401, "LOGIN_FAILED", "Benutzername oder Passwort ist ungueltig."); }
                long now = System.currentTimeMillis();
                String token = lease.tokens.issueToken(Duration.ofHours(8));
                String csrf = secret();
                String tokenHash = hash(token);
                long sessionExpiry = CsrfTokenStore.expiryAfter(now);
                pruneExpiredSessions();
                if (!sessionCsrf.register(tokenHash, hash(csrf), sessionExpiry, now)) {
                    lease.tokens.revoke(token);
                    throw new WebException(503, "CSRF_CAPACITY_EXCEEDED", "Die Sitzung kann derzeit nicht sicher initialisiert werden.");
                }
                sessionExpiries.put(tokenHash, sessionExpiry);
                if (oldToken != null) {
                    lease.tokens.revoke(oldToken);
                    sessionCsrf.removeSession(hash(oldToken));
                    sessionExpiries.remove(hash(oldToken));
                }
                pruneExpiredSessions();
                exchange.getResponseHeaders().add("Set-Cookie", AUTH_COOKIE + "=" + token + "; Path=/; SameSite=Strict; HttpOnly");
                exchange.getResponseHeaders().add("Set-Cookie", BOOT_COOKIE + "=; Path=/; SameSite=Strict; HttpOnly; Max-Age=0");
                json(exchange, 200, Map.of("login", login, "csrfToken", csrf));
            } finally {
                password = null;
                username = null;
                try { useCase.logout(); } finally { lease.tokens.authenticate(null); }
            }
        }
    }

    private void current(HttpExchange exchange) throws IOException {
        String token = cookie(exchange, AUTH_COOKIE);
        try (RuntimeCoordinator.Lease lease = runtime.acquire()) {
            lease.useCase.logout();
            if (token != null) bindSession(lease, token);
            try {
                Optional<?> login = lease.useCase.currentLogin();
                if (login.isEmpty()) { Map<String, Object> response = new LinkedHashMap<>(); response.put("login", null); json(exchange, 200, response); return; }
                String csrf = secret();
                long now = System.currentTimeMillis();
                String tokenHash = hash(token);
                Long sessionExpiry = sessionExpiries.get(tokenHash);
                pruneExpiredSessions();
                if (sessionExpiry == null || !sessionCsrf.register(tokenHash, hash(csrf), sessionExpiry, now)) {
                    throw new WebException(503, "CSRF_CAPACITY_EXCEEDED", "Die Sitzung kann derzeit nicht sicher initialisiert werden.");
                }
                pruneExpiredSessions();
                json(exchange, 200, Map.of("login", login.get(), "csrfToken", csrf));
            } finally { try { lease.useCase.logout(); } finally { lease.tokens.authenticate(null); } }
        }
    }

    private void logout(HttpExchange exchange, String token, String csrfKey) throws IOException {
        try (RuntimeCoordinator.Lease lease = runtime.acquire()) {
            lease.useCase.logout();
            try {
                if (token != null) {
                    lease.tokens.revoke(token);
                    sessionCsrf.removeSession(csrfKey);
                    sessionExpiries.remove(csrfKey);
                }
                String bootstrapToken = cookie(exchange, BOOT_COOKIE);
                if (bootstrapToken != null) bootstrap.remove(hash(bootstrapToken));
                clearCookies(exchange);
                respond(exchange, 204, "application/json", "");
            } finally { try { lease.useCase.logout(); } finally { lease.tokens.authenticate(null); } }
        }
    }

    private boolean bindSession(RuntimeCoordinator.Lease lease, String token) {
        if (token == null) return false;
        try {
            lease.assembly.withAuthenticatedSession(token);
            return true;
        } catch (IllegalStateException exception) {
            throw new WebException(401, "NOT_AUTHENTICATED", "Bitte melden Sie sich an.");
        }
    }

    private void reset(HttpExchange exchange, String path) throws IOException {
        if (!exchange.getRequestMethod().equals("POST") || !path.equals("/admin/reset")) throw new WebException(404, "NOT_FOUND", "Nicht gefunden.");
        runtime.ensureResetNotPending();
        String token = cookie(exchange, AUTH_COOKIE);
        validateCsrf(exchange, token == null ? null : hash(token));
        Map<String, Object> request = body(exchange, Set.of("confirm"));
        if (!Boolean.TRUE.equals(request.get("confirm"))) throw new WebException(400, "RESET_CONFIRMATION_REQUIRED", "Bitte bestaetigen Sie den Neustart.");
        try (RuntimeCoordinator.Lease lease = runtime.acquireForReset()) {
            lease.useCase.logout();
            if (!bindSession(lease, token)) throw new WebException(401, "NOT_AUTHENTICATED", "Bitte melden Sie sich an.");
            try {
                var login = lease.useCase.currentLogin().orElseThrow(() -> new WebException(401, "NOT_AUTHENTICATED", "Bitte melden Sie sich an."));
                var admin = lease.useCase.getRights().stream().filter(right -> right.name().equals(SecurityDefaults.ADMIN_RIGHT_NAME)).findFirst()
                        .orElseThrow(() -> new WebException(403, "ACCESS_DENIED", "Zugriff verweigert."));
                if (!lease.useCase.hasPermission(SubjectId.of(login.userId()), admin.authorityId(), lease.assembly.rootTarget()))
                    throw new WebException(403, "ACCESS_DENIED", "Zugriff verweigert.");
                runtime.markResetPending();
            } finally { try { lease.useCase.logout(); } finally { lease.tokens.authenticate(null); } }
        }
        String operationId = secret();
        resetStatus.put(operationId, "PENDING");
        Thread resetThread = new Thread(() -> {
            try {
                runtime.resetReserved(() -> {
                    sessionCsrf.clear();
                    sessionExpiries.clear();
                });
                resetStatus.put(operationId, "COMPLETED");
            } catch (WebException exception) {
                resetStatus.put(operationId, exception.code.equals("RESET_CREDENTIAL_OUTPUT_FAILED")
                        ? "CREDENTIAL_OUTPUT_FAILED" : "FAILED");
            } catch (RuntimeException exception) {
                resetStatus.put(operationId, "FAILED");
            }
        }, "web-admin-reset");
        resetThread.setDaemon(true);
        resetThread.start();
        json(exchange, 202, Map.of("operationId", operationId, "status", "PENDING"));
    }

    private void resetStatus(HttpExchange exchange, String path) throws IOException {
        if (!exchange.getRequestMethod().equals("GET")) throw new WebException(404, "NOT_FOUND", "Nicht gefunden.");
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        String host = exchange.getRequestHeaders().getFirst("Host");
        if (origin != null && !origin.equals("http://" + host)) throw new WebException(403, "REQUEST_REJECTED", "Anfrage abgelehnt.");
        String operationId = path.substring("/admin/reset/".length());
        String status = resetStatus.get(operationId);
        if (status == null) throw new WebException(404, "NOT_FOUND", "Neustartstatus nicht gefunden.");
        if (status.equals("COMPLETED")
                && consumedResetStatus.add(operationId)) clearCookies(exchange);
        if (status.equals("FAILED")) {
            json(exchange, 200, Map.of("status", status,
                    "error", Map.of("code", "RESET_FAILED", "message", "Der Neustart konnte nicht abgeschlossen werden.")));
        } else if (status.equals("CREDENTIAL_OUTPUT_FAILED")) {
            json(exchange, 200, Map.of("status", status,
                    "loginRequired", false,
                    "error", Map.of("code", "RESET_CREDENTIAL_OUTPUT_FAILED",
                            "message", "Der Neustart wurde abgebrochen; der bisherige Zustand bleibt aktiv, aber das Initialpasswort konnte nicht ausgegeben werden.")));
        } else {
            json(exchange, 200, Map.of("status", status, "loginRequired", status.equals("COMPLETED")));
        }
        if (!status.equals("PENDING")) {
            Thread cleanup = new Thread(() -> { try { Thread.sleep(60_000); } catch (InterruptedException exception) { Thread.currentThread().interrupt(); } resetStatus.remove(operationId); consumedResetStatus.remove(operationId); }, "web-admin-reset-status-cleanup");
            cleanup.setDaemon(true);
            cleanup.start();
        }
    }

    private void dispatch(HttpExchange exchange, String path, RuntimeCoordinator.Lease lease) throws IOException {
        SecurityUseCase useCase = lease.useCase;
        String method = exchange.getRequestMethod();
        String[] parts = path.split("/");
        Set<String> allowedFields = fieldsFor(path, method);
        Map<String, Object> body = allowedFields.isEmpty() ? Map.of() : body(exchange, allowedFields);
        Object result = null;
        int status = 200;
        if (allowedFields.isEmpty() && !Set.of("GET", "HEAD").contains(method)) validateEmptyBody(exchange);
        if (path.equals("/auth/password") && method.equals("POST")) {
            useCase.changeOwnPassword(new ChangeOwnPasswordCommand(string(body, "oldPassword"), string(body, "newPassword")));
            configureDemoAuthoritiesAfterAdminPasswordChange(lease);
            status = 204;
        }
        else if (path.equals("/users") && method.equals("GET")) result = useCase.getUsers();
        else if (path.equals("/users") && method.equals("POST")) { result = useCase.createUser(new CreateUserCommand(string(body, "username"), string(body, "password"))); status = 201; }
        else if (parts.length == 3 && parts[1].equals("users")) {
            UserId id = new UserId(id(parts[2]));
            if (method.equals("GET")) result = useCase.getUser(id).orElseThrow(() -> notFound());
            else if (method.equals("PUT")) result = useCase.updateUser(new UpdateUserCommand(id, string(body, "username"), nullableString(body.get("newPassword"))));
            else if (method.equals("DELETE")) { useCase.deleteUser(id); status = 204; }
            else throw notFound();
        }
        else if (path.equals("/groups") && method.equals("GET")) result = useCase.getGroups();
        else if (path.equals("/groups") && method.equals("POST")) { result = useCase.createGroup(new CreateGroupCommand(string(body, "name"))); status = 201; }
        else if (parts.length == 3 && parts[1].equals("groups")) {
            GroupId id = new GroupId(id(parts[2]));
            if (method.equals("GET")) result = useCase.getGroup(id).orElseThrow(() -> notFound());
            else if (method.equals("PATCH")) result = useCase.renameGroup(new RenameGroupCommand(id, string(body, "name")));
            else if (method.equals("DELETE")) { useCase.deleteGroup(new DeleteGroupCommand(id)); status = 204; }
            else throw notFound();
        }
        else if (parts.length == 6 && parts[1].equals("groups") && parts[3].equals("members")) { var group = new GroupId(id(parts[2])); var member = subject(parts[4], id(parts[5])); if (method.equals("PUT")) useCase.addMember(new AddMemberCommand(group, member)); else if (method.equals("DELETE")) useCase.removeMember(new RemoveMemberCommand(group, member)); else throw notFound(); status = 204; }
        else if (path.equals("/audit-events") && method.equals("GET")) result = auditEvents(exchange, lease);
        else if (path.equals("/rights") && method.equals("GET")) result = useCase.getRights();
        else if (path.equals("/rights") && method.equals("POST")) { result = useCase.createRight(new CreateRightCommand(string(body, "name"))); status = 201; }
        else if (parts.length == 3 && parts[1].equals("rights")) { var id = new RightId(id(parts[2])); if (method.equals("GET")) result = useCase.getRight(id).orElseThrow(() -> notFound()); else if (method.equals("PATCH")) result = useCase.renameRight(new RenameRightCommand(id, string(body, "name"))); else if (method.equals("DELETE")) { useCase.deleteRight(new DeleteRightCommand(id)); status = 204; } else throw notFound(); }
        else if (path.equals("/roles") && method.equals("GET")) result = useCase.getRoles();
        else if (path.equals("/roles") && method.equals("POST")) { result = useCase.createRole(new CreateRoleCommand(string(body, "name"))); status = 201; }
        else if (parts.length == 3 && parts[1].equals("roles")) { var id = new RoleId(id(parts[2])); if (method.equals("GET")) result = useCase.getRole(id).orElseThrow(() -> notFound()); else if (method.equals("PATCH")) result = useCase.renameRole(new RenameRoleCommand(id, string(body, "name"))); else if (method.equals("DELETE")) { useCase.deleteRole(new DeleteRoleCommand(id)); status = 204; } else throw notFound(); }
        else if (parts.length == 6 && parts[1].equals("roles") && parts[3].equals("authorities")) { var role = new RoleId(id(parts[2])); var authority = authority(parts[4], id(parts[5])); if (method.equals("PUT")) useCase.addRightToRole(new AddRightToRoleCommand(role, authority)); else if (method.equals("DELETE")) useCase.removeRightFromRole(new RemoveRightFromRoleCommand(role, authority)); else throw notFound(); status = 204; }
        else if (path.equals("/secured-objects/catalog") && method.equals("GET")) result = Map.of("items", catalog.stream().map(this::catalogItem).toList());
        else if (path.equals("/secured-objects") && method.equals("POST")) { var object = catalogObject(id(body.get("id")), string(body, "typeId")); useCase.registerSecuredObject(new RegisterSecuredObjectCommand(object)); status = 204; }
        else if (parts.length == 4 && parts[1].equals("secured-objects") && method.equals("DELETE")) { useCase.unregisterSecuredObject(new UnregisterSecuredObjectCommand(new SecuredObjectId(id(parts[3]), parts[2]))); status = 204; }
        else if (parts.length == 4 && parts[1].equals("secured-object-types") && parts[3].equals("authorities")) {
            if (method.equals("GET")) result = useCase.getAllowedAuthorities(parts[2]);
            else if (method.equals("PUT")) {
                exact(body, Set.of("authorityIds"));
                useCase.setAllowedAuthorities(new SetAllowedAuthoritiesCommand(parts[2], authorityIds(body.get("authorityIds"))));
                status = 204;
            } else throw notFound();
        }
        else if (path.equals("/permissions") && method.equals("POST")) { result = useCase.grantPermission(new GrantPermissionCommand(subject(body.get("subject")), authority(body.get("authority")), securedId(body.get("target")))); status = 201; }
        else if (path.equals("/permissions") && method.equals("GET")) result = useCase.getPermissions(subject(query(exchange), "subject"));
        else if (path.equals("/permissions/effective") && method.equals("GET")) result = useCase.getEffectivePermissions(subject(query(exchange), "subject"));
        else if (path.equals("/permissions/one") && method.equals("GET")) { Map<String, Object> response = new LinkedHashMap<>(); response.put("permission", useCase.getPermission(querySubject(exchange), queryAuthority(exchange), queryTarget(exchange)).orElse(null)); result = response; }
        else if (path.equals("/permissions/check") && method.equals("GET")) result = Map.of("allowed", useCase.hasPermission(querySubject(exchange), queryAuthority(exchange), queryTarget(exchange)));
        else if (parts.length == 3 && parts[1].equals("permissions") && method.equals("DELETE")) { useCase.revokePermission(new PermissionId(id(parts[2]))); status = 204; }
        else if (path.equals("/permitted-secured-objects") && method.equals("GET")) { Map<String, String> q = query(exchange); String objectType = required(q, "objectType"); if (objectType.equals("all")) result = permittedObjectsForAllTypes(exchange, useCase); else if (objectType.equals("demo.document")) result = useCase.getPermittedSecuredObjects(querySubject(exchange), queryAuthority(exchange), DemoObject.class); else if (objectType.equals(SecuritySystem.class.getName())) result = useCase.getPermittedSecuredObjects(querySubject(exchange), queryAuthority(exchange), SecuritySystem.class); else throw new WebException(400, "VALIDATION_FAILED", "Ungueltiger Objekttyp."); }
        else if (path.equals("/users-with-authority") && method.equals("GET")) result = useCase.getUsersWithAuthority(queryAuthority(exchange), queryTarget(exchange));
        else throw new WebException(404, "NOT_FOUND", "Nicht gefunden.");
        if (result == null && status != 204) throw notFound();
        if (status == 204) respond(exchange, status, "application/json", ""); else json(exchange, status, result);
    }

    private AuditQueryService.AuditPage auditEvents(HttpExchange exchange, RuntimeCoordinator.Lease lease) {
        var login = lease.useCase.currentLogin()
                .orElseThrow(() -> new WebException(401, "NOT_AUTHENTICATED", "Bitte melden Sie sich an."));
        RightView admin = lease.useCase.getRights().stream()
                .filter(right -> right.name().equals(SecurityDefaults.ADMIN_RIGHT_NAME))
                .findFirst().orElseThrow(() -> new WebException(403, "ACCESS_DENIED", "Zugriff verweigert."));
        if (!lease.useCase.hasPermission(SubjectId.of(login.userId()), admin.authorityId(), lease.assembly.rootTarget()))
            throw new WebException(403, "ACCESS_DENIED", "Zugriff verweigert.");
        Map<String, String> query = auditQuery(exchange);
        return lease.auditQueryService.page(query.get("cursor"));
    }

    private Map<String, String> auditQuery(HttpExchange exchange) {
        String raw = exchange.getRequestURI().getRawQuery();
        if (raw == null || raw.isEmpty()) return Map.of();
        String[] parts = raw.split("&", -1);
        if (parts.length != 1 || !parts[0].startsWith("cursor="))
            throw new WebException(400, "VALIDATION_FAILED", "Ungueltige Abfrage.");
        try {
            return Map.of("cursor", java.net.URLDecoder.decode(parts[0].substring("cursor=".length()), StandardCharsets.UTF_8));
        } catch (IllegalArgumentException exception) {
            throw new WebException(400, "VALIDATION_FAILED", "Ungueltige Abfrage.");
        }
    }

    private Set<String> fieldsFor(String path, String method) {
        if (path.equals("/auth/password")) return Set.of("oldPassword", "newPassword");
        if (path.equals("/admin/reset")) return Set.of("confirm");
        if (path.equals("/users") && method.equals("POST")) return Set.of("username", "password");
        if (path.matches("/users/[0-9]+") && method.equals("PUT")) return Set.of("username", "newPassword");
        if (path.equals("/groups") && method.equals("POST") || path.matches("/groups/[0-9]+") && method.equals("PATCH") || path.equals("/rights") && method.equals("POST") || path.matches("/rights/[0-9]+") && method.equals("PATCH") || path.equals("/roles") && method.equals("POST") || path.matches("/roles/[0-9]+") && method.equals("PATCH")) return Set.of("name");
        if (path.equals("/secured-objects")) return Set.of("id", "typeId");
        if (path.matches("/secured-object-types/[^/]+/authorities") && method.equals("PUT")) return Set.of("authorityIds");
        if (path.equals("/permissions")) return Set.of("subject", "authority", "target");
        if (path.equals("/admin/reset")) return Set.of("confirm");
        return Set.of();
    }

    private void validateOrigin(HttpExchange exchange) {
        String origin = exchange.getRequestHeaders().getFirst("Origin");
        String host = exchange.getRequestHeaders().getFirst("Host");
        if (origin == null || host == null || !origin.equals("http://" + host)) throw new WebException(403, "REQUEST_REJECTED", "Anfrage abgelehnt.");
    }
    private boolean validHost(HttpExchange exchange) { String host = exchange.getRequestHeaders().getFirst("Host"); if (host == null) return false; return host.equals("localhost:" + serverPort(exchange)) || host.equals("127.0.0.1:" + serverPort(exchange)) || host.equals("[::1]:" + serverPort(exchange)); }
    private int serverPort(HttpExchange exchange) { return exchange.getLocalAddress().getPort(); }
    private void validateCsrf(HttpExchange exchange, String key) {
        String supplied = exchange.getRequestHeaders().getFirst("X-CSRF-Token");
        if (key == null) {
            String nonce = cookie(exchange, BOOT_COOKIE);
            consumeBootstrap(nonce, supplied);
        } else {
            if (supplied == null || !sessionCsrf.contains(key, hash(supplied), System.currentTimeMillis())) throw new WebException(403, "REQUEST_REJECTED", "Anfrage abgelehnt.");
        }
    }
    private void consumeBootstrap(String nonce, String supplied) {
        if (nonce == null || supplied == null) throw new WebException(403, "REQUEST_REJECTED", "Anfrage abgelehnt.");
        Long expiry = bootstrap.remove(hash(nonce));
        if (expiry == null || expiry < System.currentTimeMillis() || !MessageDigest.isEqual(nonce.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) throw new WebException(403, "REQUEST_REJECTED", "Anfrage abgelehnt.");
    }
    private Map<String, Object> body(HttpExchange exchange, Set<String> allowed) throws IOException {
        String type = exchange.getRequestHeaders().getFirst("Content-Type");
        if (type == null || !type.toLowerCase(Locale.ROOT).startsWith("application/json")) throw new WebException(415, "UNSUPPORTED_MEDIA_TYPE", "JSON wird erwartet.");
        byte[] bytes = exchange.getRequestBody().readNBytes(BODY_LIMIT + 1);
        if (bytes.length > BODY_LIMIT) throw new WebException(413, "REQUEST_TOO_LARGE", "Anfrage zu gross.");
        try {
            Map<String, Object> values = Json.object(new String(bytes, StandardCharsets.UTF_8));
            if (!allowed.containsAll(values.keySet())) throw new IllegalArgumentException();
            return values;
        } catch (RuntimeException exception) { throw new WebException(400, "VALIDATION_FAILED", "Die Eingaben konnten nicht verarbeitet werden."); }
    }
    private void validateEmptyBody(HttpExchange exchange) throws IOException {
        if (exchange.getRequestBody().readNBytes(1).length > 0) throw new WebException(400, "VALIDATION_FAILED", "Die Eingaben konnten nicht verarbeitet werden.");
    }
    private String cookie(HttpExchange exchange, String name) { String header = exchange.getRequestHeaders().getFirst("Cookie"); if (header == null) return null; for (String item : header.split(";")) { String[] pair = item.trim().split("=", 2); if (pair.length == 2 && pair[0].equals(name) && pair[1].length() < 512) return pair[1]; } return null; }
    private String secret() { byte[] value = new byte[32]; random.nextBytes(value); return Base64.getUrlEncoder().withoutPadding().encodeToString(value); }
    private String hash(String value) { try { return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); } catch (Exception exception) { throw new IllegalStateException(); } }
    private void pruneExpiredSessions() { long now = System.currentTimeMillis(); bootstrap.entrySet().removeIf(entry -> entry.getValue() < now); sessionCsrf.pruneExpired(now); sessionExpiries.entrySet().removeIf(entry -> entry.getValue() <= now); while (bootstrap.size() > 10_000) bootstrap.keySet().stream().findAny().ifPresent(bootstrap::remove); }
    private void clearCookies(HttpExchange exchange) { exchange.getResponseHeaders().add("Set-Cookie", AUTH_COOKIE + "=; Path=/; SameSite=Strict; HttpOnly; Max-Age=0"); exchange.getResponseHeaders().add("Set-Cookie", BOOT_COOKIE + "=; Path=/; SameSite=Strict; HttpOnly; Max-Age=0"); }
    private void json(HttpExchange exchange, int status, Object body) throws IOException { respond(exchange, status, "application/json; charset=utf-8", Json.stringify(body)); }
    private void respond(HttpExchange exchange, int status, String type, String body) throws IOException { exchange.getResponseHeaders().set("Content-Type", type); byte[] bytes = body.getBytes(StandardCharsets.UTF_8); exchange.sendResponseHeaders(status, status == 204 ? -1 : bytes.length); if (status != 204) exchange.getResponseBody().write(bytes); }
    private void fail(HttpExchange exchange, Throwable exception, String requestId) throws IOException {
        WebException error = exception instanceof WebException web ? web : mapFailure(exception);
        if (error.status == 500) logUnexpectedFailure(exchange, exception, requestId);
        Map<String, Object> body = Map.of("error", Map.of("code", error.code, "message", error.getMessage(), "requestId", requestId));
        try { json(exchange, error.status, body); } catch (IOException ignored) { exchange.close(); }
    }

    /** Logs only class name and top stack frames: no message, body, header, cookie or query data. */
    private void logUnexpectedFailure(HttpExchange exchange, Throwable exception, String requestId) {
        try {
            StringBuilder frames = new StringBuilder();
            StackTraceElement[] stack = exception.getStackTrace();
            for (int index = 0; index < Math.min(LOGGED_STACK_FRAMES, stack.length); index++) {
                frames.append(System.lineSeparator()).append("    at ").append(stack[index]);
            }
            String rawPath = exchange.getRequestURI().getRawPath();
            LOGGER.log(Level.SEVERE, "Unerwarteter Fehler requestId={0} {1} {2}: {3}{4}", new Object[] {
                    requestId, exchange.getRequestMethod(), rawPath, exception.getClass().getName(), frames});
        } catch (RuntimeException loggingFailure) {
            LOGGER.log(Level.SEVERE, "Unerwarteter Fehler requestId={0}", requestId);
        }
    }
    private WebException mapFailure(Throwable error) {
        if (error instanceof NotAuthenticatedException) return new WebException(401, "NOT_AUTHENTICATED", "Bitte melden Sie sich an.");
        if (error instanceof PasswordChangeRequiredException) return new WebException(403, "PASSWORD_CHANGE_REQUIRED", "Bitte aendern Sie zuerst Ihr Passwort.");
        if (error instanceof AccessDeniedException || error instanceof PrivilegeEscalationException) return new WebException(403, "ACCESS_DENIED", "Zugriff verweigert.");
        if (error instanceof NotFoundException) return new WebException(404, "NOT_FOUND", "Nicht gefunden.");
        if (error instanceof ValidationException) return new WebException(400, "VALIDATION_FAILED", "Die Eingaben konnten nicht verarbeitet werden.");
        if (error instanceof SecurityDomainException) return new WebException(409, "CONFLICT", "Die Bibliothek hat die Aenderung abgelehnt.");
        if (error instanceof RejectedExecutionException) return new WebException(503, "SERVER_BUSY", "Der Server ist ausgelastet.");
        if (error instanceof IllegalArgumentException || error instanceof NullPointerException) return new WebException(400, "VALIDATION_FAILED", "Die Eingaben konnten nicht verarbeitet werden.");
        return new WebException(500, "INTERNAL_ERROR", "Ein interner Fehler ist aufgetreten.");
    }
    private WebException notFound() { return new WebException(404, "NOT_FOUND", "Nicht gefunden."); }
    private long id(String value) { try { long id = Long.parseLong(value); if (id <= 0 || id > 9_007_199_254_740_991L) throw new NumberFormatException(); return id; } catch (RuntimeException exception) { throw new WebException(400, "VALIDATION_FAILED", "Ungueltige Kennung."); } }
    private long id(Object value) { if (!(value instanceof Number number)) throw new WebException(400, "VALIDATION_FAILED", "Ungueltige Kennung."); try { long id = new java.math.BigDecimal(number.toString()).longValueExact(); if (id <= 0 || id > 9_007_199_254_740_991L) throw new ArithmeticException(); return id; } catch (ArithmeticException exception) { throw new WebException(400, "VALIDATION_FAILED", "Ungueltige Kennung."); } }
    private String string(Map<String, Object> values, String name) { Object value = values.get(name); if (!(value instanceof String text) || text.isBlank()) throw new WebException(400, "VALIDATION_FAILED", "Die Eingaben konnten nicht verarbeitet werden."); return text; }
    private String nullableString(Object value) { if (value == null) return null; if (!(value instanceof String text)) throw new WebException(400, "VALIDATION_FAILED", "Die Eingaben konnten nicht verarbeitet werden."); return text; }
    private SubjectId subject(String type, long id) { try { return new SubjectId(SubjectType.valueOf(type), id); } catch (RuntimeException exception) { throw new WebException(400, "VALIDATION_FAILED", "Ungueltiger Subjekttyp."); } }
    private SubjectId subject(Object value) { Map<String,Object> map = object(value); exact(map, Set.of("type", "value")); return subject(String.valueOf(map.get("type")), id(map.get("value"))); }
    private AuthorityId authority(String type, long id) { try { return new AuthorityId(AuthorityType.valueOf(type), id); } catch (RuntimeException exception) { throw new WebException(400, "VALIDATION_FAILED", "Ungueltiger Autoritaetstyp."); } }
    private AuthorityId authority(Object value) { Map<String,Object> map = object(value); exact(map, Set.of("type", "value")); return authority(String.valueOf(map.get("type")), id(map.get("value"))); }
    private Set<AuthorityId> authorityIds(Object value) {
        if (!(value instanceof List<?> values)) throw new WebException(400, "VALIDATION_FAILED", "Die Eingaben konnten nicht verarbeitet werden.");
        Set<AuthorityId> authorities = new LinkedHashSet<>();
        for (Object item : values) authorities.add(authority(item));
        return authorities;
    }
    private SecuredObjectId securedId(Object value) { Map<String,Object> map = object(value); exact(map, Set.of("id", "typeId")); return new SecuredObjectId(id(map.get("id")), string(map, "typeId")); }
    private Map<String,Object> object(Object value) { if (!(value instanceof Map<?,?> raw)) throw new WebException(400, "VALIDATION_FAILED", "Die Eingaben konnten nicht verarbeitet werden."); Map<String,Object> map = new LinkedHashMap<>(); raw.forEach((key,item) -> map.put((String) key,item)); return map; }
    private void exact(Map<String,Object> map, Set<String> keys) { if (!map.keySet().equals(keys)) throw new WebException(400, "VALIDATION_FAILED", "Die Eingaben konnten nicht verarbeitet werden."); }
    private SecuredObject catalogObject(long id, String type) { return catalog.stream().filter(object -> object.getId() == id && object.getTypeId().equals(type)).findFirst().orElseThrow(() -> new WebException(404, "NOT_FOUND", "Demo-Objekt nicht gefunden.")); }
    private Map<String, Object> catalogItem(SecuredObject object) { String label = object instanceof DemoObject demo ? "Demo-Dokument " + demo.id() : object instanceof SecuritySystem ? "SecuritySystem" : "Abgesichertes Objekt"; return Map.of("id", object.getId(), "typeId", object.getTypeId(), "label", label); }
    private List<de.oopexpert.security.ports.inbound.view.SecuredObjectView> permittedObjectsForAllTypes(HttpExchange exchange, SecurityUseCase useCase) {
        SubjectId subject = querySubject(exchange);
        AuthorityId authority = queryAuthority(exchange);
        List<de.oopexpert.security.ports.inbound.view.SecuredObjectView> result = new ArrayList<>();
        result.addAll(useCase.getPermittedSecuredObjects(subject, authority, DemoObject.class));
        result.addAll(useCase.getPermittedSecuredObjects(subject, authority, SecuritySystem.class));
        return result;
    }
    private Map<String,String> query(HttpExchange exchange) { Map<String,String> result = new HashMap<>(); String raw = exchange.getRequestURI().getRawQuery(); if (raw != null) for (String pair : raw.split("&")) { String[] parts = pair.split("=",2); if (parts.length != 2) throw new WebException(400,"VALIDATION_FAILED","Ungueltige Abfrage."); String key = java.net.URLDecoder.decode(parts[0], StandardCharsets.UTF_8); String value = java.net.URLDecoder.decode(parts[1], StandardCharsets.UTF_8); if (!ALLOWED_QUERY_FIELDS.contains(key) || result.put(key, value) != null) throw new WebException(400,"VALIDATION_FAILED","Ungueltige Abfrage."); } if (result.size() > 8) throw new WebException(400,"VALIDATION_FAILED","Ungueltige Abfrage."); return result; }
    private SubjectId querySubject(HttpExchange exchange) { Map<String,String> q=query(exchange); return subject(required(q,"subjectType"),id(required(q,"subjectId"))); }
    private AuthorityId queryAuthority(HttpExchange exchange) { Map<String,String> q=query(exchange); return authority(required(q,"authorityType"),id(required(q,"authorityId"))); }
    private SecuredObjectId queryTarget(HttpExchange exchange) { Map<String,String> q=query(exchange); return new SecuredObjectId(id(required(q,"targetId")),required(q,"targetTypeId")); }
    private String required(Map<String,String> map,String key) { String value=map.get(key); if(value==null) throw new WebException(400,"VALIDATION_FAILED","Ungueltige Abfrage."); return value; }
    private SubjectId subject(Map<String,String> query,String prefix) { return subject(required(query,prefix+"Type"),id(required(query,prefix+"Id"))); }
}
