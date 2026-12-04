package com.example.backend.security;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.concurrent.ConcurrentHashMap;

/**
 * Locks an email out for 15 minutes after 5 failed logins.
 * In memory only: a restart clears it, and it works per server instance.
 */
@Service
public class LoginAttemptService {

    private static final int MAX_FAILURES = 5;
    private static final long LOCK_MS = 15 * 60 * 1000L;

    private record State(int failures, long lockedUntil) {}

    private final ConcurrentHashMap<String, State> states = new ConcurrentHashMap<>();

    /** Throws 429 if this email is currently locked. */
    public void checkAllowed(String key) {
        State s = states.get(key);
        long now = System.currentTimeMillis();
        if (s != null && s.lockedUntil() > now) {
            long minutes = Math.max(1, (s.lockedUntil() - now + 59_999) / 60_000);
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Too many failed attempts. Try again in " + minutes + " minute(s)");
        }
    }

    public void recordFailure(String key) {
        long now = System.currentTimeMillis();
        states.merge(key, new State(1, 0), (old, ignored) -> {
            boolean lockExpired = old.lockedUntil() != 0 && old.lockedUntil() <= now;
            int failures = lockExpired ? 1 : old.failures() + 1;
            long lockedUntil = failures >= MAX_FAILURES ? now + LOCK_MS : 0;
            return new State(failures, lockedUntil);
        });
    }

    public void reset(String key) {
        states.remove(key);
    }
}