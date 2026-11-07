package de.oopexpert.security.adapters.outbound.inmemory;

import de.oopexpert.security.domain.model.LoginSession;
import de.oopexpert.security.domain.model.User;
import de.oopexpert.security.domain.model.ids.UserId;
import de.oopexpert.security.ports.outbound.SessionPort;
import de.oopexpert.security.ports.outbound.SessionTokenPort;
import de.oopexpert.security.ports.outbound.UserRepositoryPort;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/** Process-local, opaque session tokens for an InMemory security assembly. */
public final class InMemorySessionTokenStore implements SessionTokenPort {

    private static final int TOKEN_BYTES = 32;

    private final SessionPort session;
    private final UserRepositoryPort users;
    private final SecureRandom secureRandom = new SecureRandom();
    private final ConcurrentHashMap<String, TokenRecord> tokens = new ConcurrentHashMap<>();
    private final ThreadLocal<String> currentToken = new ThreadLocal<>();

    public InMemorySessionTokenStore(SessionPort session, UserRepositoryPort users) {
        this.session = Objects.requireNonNull(session, "session must not be null");
        this.users = Objects.requireNonNull(users, "users must not be null");
    }

    @Override
    public String issueToken(Duration lifetime) {
        Objects.requireNonNull(lifetime, "lifetime must not be null");
        if (lifetime.isZero() || lifetime.isNegative()) {
            throw new IllegalArgumentException("lifetime must be positive");
        }
        long lifetimeMillis = Math.max(1, lifetime.toMillis());
        LoginSession login = session.get()
                .orElseThrow(() -> new IllegalStateException("A logged-in user is required to issue a session token"));
        users.findUserById(login.userId())
                .orElseThrow(() -> new IllegalStateException("A logged-in user is required to issue a session token"));

        byte[] random = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(random);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        long expiresAt = Math.addExact(System.currentTimeMillis(), lifetimeMillis);
        synchronized (tokens) {
            pruneExpiredTokens(System.currentTimeMillis());
            tokens.put(hashToken(token), new TokenRecord(login.userId(), expiresAt));
        }
        currentToken.set(token);
        return token;
    }

    @Override
    public boolean authenticate(String token) {
        clearThreadContext();
        if (token == null || token.isBlank()) {
            return false;
        }

        String tokenHash = hashToken(token);
        synchronized (tokens) {
            pruneExpiredTokens(System.currentTimeMillis());
            TokenRecord record = tokens.get(tokenHash);
            if (record == null) {
                return false;
            }
            if (record.expiresAtMillis() <= System.currentTimeMillis()) {
                tokens.remove(tokenHash, record);
                return false;
            }

            Optional<User> user = users.findUserById(record.userId());
            if (user.isEmpty()) {
                tokens.remove(tokenHash, record);
                return false;
            }

            User authenticatedUser = user.orElseThrow();
            session.set(new LoginSession(authenticatedUser.getSubjectId().asUserId(), authenticatedUser.getName(),
                    System.currentTimeMillis()));
            currentToken.set(token);
            return true;
        }
    }

    @Override
    public void revoke(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        String tokenHash = hashToken(token);
        synchronized (tokens) {
            pruneExpiredTokens(System.currentTimeMillis());
            tokens.remove(tokenHash);
        }
        if (token.equals(currentToken.get())) {
            clearThreadContext();
        }
    }

    @Override
    public int revokeAllForUser(UserId userId) {
        Objects.requireNonNull(userId, "userId must not be null");
        synchronized (tokens) {
            pruneExpiredTokens(System.currentTimeMillis());
            int before = tokens.size();
            tokens.entrySet().removeIf(entry -> entry.getValue().userId().equals(userId));
            return before - tokens.size();
        }
    }

    @Override
    public Optional<String> currentToken() {
        return Optional.ofNullable(currentToken.get());
    }

    private void clearThreadContext() {
        currentToken.remove();
        session.clear();
    }

    private void pruneExpiredTokens(long now) {
        tokens.entrySet().removeIf(entry -> entry.getValue().expiresAtMillis() <= now);
    }

    private static String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    private record TokenRecord(UserId userId, long expiresAtMillis) {
    }
}
