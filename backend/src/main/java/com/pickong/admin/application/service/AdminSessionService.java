package com.pickong.admin.application.service;

import com.pickong.admin.application.port.in.AdminSessionUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AdminSessionService implements AdminSessionUseCase {
    private static final long WINDOW = Duration.ofMinutes(1).toNanos();
    private static final int REQUESTS_PER_ADDRESS = 10;
    private static final int MAX_ADDRESSES = 1024;

    private final AdminAccountPort admins;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final String unknownAccountHash = passwords.encode(UUID.randomUUID().toString());
    private final Map<String, Attempts> attempts = new HashMap<>();

    public AdminSessionService(AdminAccountPort admins) {
        this.admins = admins;
    }

    @Override
    public Account authenticate(String username, String password, String clientAddress) {
        if (username == null || username.isBlank() || username.length() > 50 || password == null
                || password.isEmpty() || password.length() > 72 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        recordAttempt(clientAddress);
        var credentials = admins.findCredentials(username.strip());
        String hash = credentials.map(AdminAccountPort.Credentials::passwordHash).orElse(unknownAccountHash);
        boolean matches = passwords.matches(password, hash);
        if (!matches || credentials.isEmpty() || !credentials.get().active()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return credentials.get().account();
    }

    @Override
    public Account activeAccount(long adminId) {
        return admins.findActiveAccount(adminId).orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }

    private synchronized void recordAttempt(String address) {
        long now = System.nanoTime();
        attempts.values().removeIf(entry -> now - entry.started() >= WINDOW);
        var current = attempts.get(address);
        if (current == null && attempts.size() >= MAX_ADDRESSES
                || current != null && current.count() >= REQUESTS_PER_ADDRESS) {
            throw new BusinessException(CommonErrorCode.TOO_MANY_REQUESTS);
        }
        attempts.put(address, current == null ? new Attempts(now, 1) : new Attempts(current.started(), current.count() + 1));
    }

    private record Attempts(long started, int count) { }
}
