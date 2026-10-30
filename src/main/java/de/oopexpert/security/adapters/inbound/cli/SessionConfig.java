package de.oopexpert.security.adapters.inbound.cli;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.FileOwnerAttributeView;
import java.nio.file.attribute.UserPrincipal;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Properties;
import java.util.Set;

/** Local kubectl-style contexts and the current bearer token. */
public final class SessionConfig {

    private static final String CONTEXT_PREFIX = "context.";

    private SessionConfig() {
    }

    public static Path path() {
        String systemConfigured = System.getProperty("security.config");
        if (systemConfigured != null && !systemConfigured.isBlank()) return Path.of(systemConfigured);
        String configured = System.getenv("SECURITY_CONFIG");
        return configured == null || configured.isBlank()
                ? Path.of(System.getProperty("user.home"), ".security", "config.properties")
                : Path.of(configured);
    }

    public static String currentContext() {
        return load().getProperty("current-context", "default");
    }

    public static void useContext(String name) {
        Properties properties = load();
        if (properties.getProperty(contextKey(name, "jdbc-url")) == null) {
            throw new IllegalArgumentException("Unbekannter Context: " + name);
        }
        properties.setProperty("current-context", name);
        save(properties);
    }

    public static void setContext(String name, String jdbcUrl) {
        if (name.isBlank() || jdbcUrl.isBlank()) {
            throw new IllegalArgumentException("Context-Name und JDBC-URL duerfen nicht leer sein.");
        }
        Properties properties = load();
        properties.setProperty(contextKey(name, "jdbc-url"), jdbcUrl);
        properties.setProperty("current-context", name);
        save(properties);
    }

    public static String jdbcUrl() {
        String context = currentContext();
        String envUrl = System.getenv("SECURITY_JDBC_URL");
        String url = envUrl == null || envUrl.isBlank()
                ? load().getProperty(contextKey(context, "jdbc-url"))
                : envUrl;
        if (url == null || url.isBlank()) {
            throw new IllegalStateException("Kein JDBC-Context konfiguriert. Nutze: config set-context <name> <jdbcUrl>");
        }
        return url;
    }

    public static java.util.List<String> contexts() {
        return load().stringPropertyNames().stream()
                .filter(key -> key.startsWith(CONTEXT_PREFIX) && key.endsWith(".jdbc-url"))
                .map(key -> key.substring(CONTEXT_PREFIX.length(), key.length() - ".jdbc-url".length()))
                .sorted()
                .toList();
    }

    public static java.util.Map<String, Object> view() {
        Properties properties = load();
        java.util.Map<String, Object> contextValues = new java.util.LinkedHashMap<>();
        for (String context : contexts()) {
            String jdbcUrl = properties.getProperty(contextKey(context, "jdbc-url"));
            contextValues.put(context, java.util.Map.of("jdbcUrl", redactCredentials(jdbcUrl)));
        }
        return java.util.Map.of("currentContext", currentContext(), "contexts", contextValues);
    }

    private static String redactCredentials(String value) {
        int scheme = value.indexOf("://");
        int at = value.indexOf('@', scheme + 3);
        if (scheme >= 0 && at > scheme + 3) {
            return value.substring(0, scheme + 3) + "***@" + value.substring(at + 1);
        }
        return value;
    }

    public static String token() {
        return tokenOptional().orElseThrow(() -> new IllegalStateException(
                "Kein gueltiges Session-Token fuer Context '" + currentContext() + "'. Bitte login --session ausfuehren."));
    }

    public static java.util.Optional<String> tokenOptional() {
        Properties properties = load();
        String context = currentContext();
        String token = properties.getProperty(contextKey(context, "token"));
        String expires = properties.getProperty(contextKey(context, "expires-at"));
        boolean validExpiry;
        try {
            validExpiry = expires != null && Instant.parse(expires).isAfter(Instant.now());
        } catch (RuntimeException invalidExpiry) {
            validExpiry = false;
        }
        if (token == null || token.isBlank() || !validExpiry) {
            clearToken();
            return java.util.Optional.empty();
        }
        return java.util.Optional.of(token);
    }

    public static void storeToken(String token, Instant expiresAt) {
        Properties properties = load();
        String context = currentContext();
        properties.setProperty(contextKey(context, "token"), token);
        properties.setProperty(contextKey(context, "expires-at"), expiresAt.toString());
        save(properties);
    }

    public static void clearToken() {
        Properties properties = load();
        String context = currentContext();
        properties.remove(contextKey(context, "token"));
        properties.remove(contextKey(context, "expires-at"));
        save(properties);
    }

    private static Properties load() {
        Properties properties = new Properties();
        Path path = path();
        if (Files.exists(path)) {
            try (var input = Files.newInputStream(path)) {
                properties.load(input);
            } catch (IOException failure) {
                throw new IllegalStateException("CLI-Config kann nicht gelesen werden: " + path, failure);
            }
        }
        return properties;
    }

    private static void save(Properties properties) {
        Path path = path().toAbsolutePath().normalize();
        Path parent = path.getParent();
        Path temporary = null;
        try {
            Files.createDirectories(parent);
            Path defaultConfigDirectory = Path.of(System.getProperty("user.home"), ".security").toAbsolutePath().normalize();
            if (parent.equals(defaultConfigDirectory)) {
                restrictPermissions(parent, true);
            }
            temporary = Files.createTempFile(parent, ".security-config-", ".tmp");
            restrictPermissions(temporary, false);
            try (var output = Files.newOutputStream(temporary)) {
                properties.store(output, "Security CLI contexts");
            }
            restrictPermissions(temporary, false);
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
            restrictPermissions(path, false);
        } catch (IOException failure) {
            throw new IllegalStateException("CLI-Config kann nicht gespeichert werden: " + path, failure);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                    // Best effort cleanup; temp file remains owner-restricted.
                }
            }
        }
    }

    private static void restrictPermissions(Path path, boolean directory) throws IOException {
        try {
            Set<PosixFilePermission> permissions = directory
                    ? EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE,
                            PosixFilePermission.OWNER_EXECUTE)
                    : EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(path, permissions);
            return;
        } catch (UnsupportedOperationException ignored) {
            // Use an explicit current-user ACL on Windows.
        }
        AclFileAttributeView aclView = Files.getFileAttributeView(path, AclFileAttributeView.class);
        FileOwnerAttributeView ownerView = Files.getFileAttributeView(path, FileOwnerAttributeView.class);
        if (aclView == null || ownerView == null) {
            throw new IOException("Filesystem does not support POSIX permissions or ACLs: " + path);
        }
        UserPrincipal owner = ownerView.getOwner();
        AclEntry ownerOnly = AclEntry.newBuilder()
                .setType(AclEntryType.ALLOW)
                .setPrincipal(owner)
                .setPermissions(directory
                        ? EnumSet.of(AclEntryPermission.READ_DATA, AclEntryPermission.WRITE_DATA,
                                AclEntryPermission.APPEND_DATA, AclEntryPermission.READ_ATTRIBUTES,
                                AclEntryPermission.WRITE_ATTRIBUTES, AclEntryPermission.READ_ACL,
                                AclEntryPermission.WRITE_ACL, AclEntryPermission.SYNCHRONIZE,
                                AclEntryPermission.DELETE_CHILD, AclEntryPermission.DELETE)
                        : EnumSet.allOf(AclEntryPermission.class))
                .build();
        aclView.setAcl(java.util.List.of(ownerOnly));
    }

    private static String contextKey(String name, String key) {
        return CONTEXT_PREFIX + name + "." + key;
    }
}
