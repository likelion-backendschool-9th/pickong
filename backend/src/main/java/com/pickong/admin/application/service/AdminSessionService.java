package com.pickong.admin.application.service;

import com.pickong.admin.application.dto.AdminAccount;
import com.pickong.admin.application.port.in.AdminSessionUseCase;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AdminSessionService implements AdminSessionUseCase {
    private final AdminAccountPort admins;
    private final BCryptPasswordEncoder passwords = new BCryptPasswordEncoder();
    private final String unknownAccountHash = passwords.encode(UUID.randomUUID().toString());
    private final AdminLoginAttempts attempts = new AdminLoginAttempts(System::nanoTime);
    private final Clock clock;

    public AdminSessionService(AdminAccountPort admins, Clock clock) {
        this.admins = admins;
        this.clock = clock;
    }

    @Override
    public AdminAccount authenticate(String username, String password, String clientAddress) {
        if (username == null || username.isBlank() || username.length() > 50 || password == null
                || password.isEmpty() || password.length() > 72 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String accountName = username.strip();
        attempts.acquire(clientAddress, accountName);
        var credentials = admins.findCredentials(accountName);
        String hash = credentials.map(AdminAccountPort.Credentials::passwordHash).orElse(unknownAccountHash);
        boolean matches = passwords.matches(password, hash);
        if (!matches || credentials.isEmpty() || !credentials.get().active()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        admins.recordLogin(credentials.get().account().id(), OffsetDateTime.now(clock));
        return credentials.get().account();
    }

    @Override
    public AdminAccount activeAccount(long adminId) {
        return admins.findActiveAccount(adminId).orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }
}
