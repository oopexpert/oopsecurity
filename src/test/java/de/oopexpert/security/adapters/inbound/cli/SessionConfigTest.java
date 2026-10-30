package de.oopexpert.security.adapters.inbound.cli;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.FileOwnerAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SessionConfigTest {

    private final String previousPath = System.getProperty("security.config");
    private final Path configPath = Path.of(System.getProperty("java.io.tmpdir"), "security-config-test",
            "contexts.properties");

    @AfterEach
    void cleanConfig() throws Exception {
        if (previousPath == null) System.clearProperty("security.config");
        else System.setProperty("security.config", previousPath);
        Files.deleteIfExists(configPath);
        Files.deleteIfExists(configPath.getParent());
    }

    @Test
    void storesContextsAndRedactsCredentialsFromView() {
        System.setProperty("security.config", configPath.toString());
        SessionConfig.setContext("local", "jdbc:postgresql://dbuser:dbpass@localhost:55432/security");
        SessionConfig.storeToken("bearer-secret", Instant.now().plusSeconds(3600));

        assertEquals("local", SessionConfig.currentContext());
        assertEquals("jdbc:postgresql://***@localhost:55432/security",
                ((java.util.Map<?, ?>) ((java.util.Map<?, ?>) SessionConfig.view().get("contexts"))
                        .get("local")).get("jdbcUrl"));
        assertFalse(JsonWriter.write(SessionConfig.view()).contains("bearer-secret"));
    }

    @Test
    void writesConfigWithOwnerOnlyPermissions() throws Exception {
        System.setProperty("security.config", configPath.toString());
        SessionConfig.setContext("local", "jdbc:postgresql://localhost/security");

        try {
            Set<PosixFilePermission> permissions = Files.getPosixFilePermissions(configPath);
            assertTrue(permissions.stream().noneMatch(permission -> permission.name().startsWith("GROUP_")
                    || permission.name().startsWith("OTHERS_")));
        } catch (UnsupportedOperationException noPosixPermissions) {
            AclFileAttributeView aclView = Files.getFileAttributeView(configPath, AclFileAttributeView.class);
            FileOwnerAttributeView ownerView = Files.getFileAttributeView(configPath, FileOwnerAttributeView.class);
            assertTrue(aclView != null && ownerView != null);
            try {
                var owner = ownerView.getOwner();
                assertTrue(aclView.getAcl().stream().allMatch(entry -> entry.principal().equals(owner)));
            } catch (java.io.IOException failure) {
                throw new AssertionError(failure);
            }
        }
    }
}
