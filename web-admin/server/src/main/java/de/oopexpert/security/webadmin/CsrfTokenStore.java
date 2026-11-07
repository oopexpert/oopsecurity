package de.oopexpert.security.webadmin;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

final class CsrfTokenStore {
    private static final int MAX_SESSIONS = 10_000;
    private static final int MAX_TOKENS_PER_SESSION = 16;

    private final Map<String, Map<String, Long>> tokensBySession = new HashMap<>();

    synchronized boolean register(String sessionHash, String csrfHash, long expiresAt, long now) {
        if (expiresAt <= now) return false;
        pruneExpired(now);
        Map<String, Long> csrfTokens = tokensBySession.get(sessionHash);
        if (csrfTokens == null) {
            if (tokensBySession.size() >= MAX_SESSIONS) return false;
            csrfTokens = new HashMap<>();
            tokensBySession.put(sessionHash, csrfTokens);
        }
        if (!csrfTokens.containsKey(csrfHash) && csrfTokens.size() >= MAX_TOKENS_PER_SESSION) return false;
        csrfTokens.put(csrfHash, expiresAt);
        return true;
    }

    synchronized boolean contains(String sessionHash, String csrfHash, long now) {
        pruneExpired(now);
        Map<String, Long> csrfTokens = tokensBySession.get(sessionHash);
        if (csrfTokens == null) return false;
        boolean matches = false;
        for (String storedHash : csrfTokens.keySet()) {
            matches |= MessageDigest.isEqual(storedHash.getBytes(StandardCharsets.UTF_8), csrfHash.getBytes(StandardCharsets.UTF_8));
        }
        return matches;
    }

    synchronized void removeSession(String sessionHash) {
        tokensBySession.remove(sessionHash);
    }

    synchronized void clear() {
        tokensBySession.clear();
    }

    synchronized void pruneExpired(long now) {
        Iterator<Map.Entry<String, Map<String, Long>>> sessions = tokensBySession.entrySet().iterator();
        while (sessions.hasNext()) {
            Map<String, Long> csrfTokens = sessions.next().getValue();
            csrfTokens.entrySet().removeIf(entry -> entry.getValue() <= now);
            if (csrfTokens.isEmpty()) sessions.remove();
        }
    }

    static long expiryAfter(long now) {
        return now + Duration.ofHours(8).toMillis();
    }
}
