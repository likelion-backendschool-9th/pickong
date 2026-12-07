package com.pickong.admin.application.service;

import com.pickong.admin.application.dto.AdminAccount;
import com.pickong.admin.application.dto.AdminLogin;
import com.pickong.admin.application.port.in.AdminSessionUseCase;
import com.pickong.admin.application.dto.AdminAccessLogEntry;
import com.pickong.admin.application.port.out.AdminAccessLogPort;
import com.pickong.admin.application.port.out.AdminAccountPort;
import com.pickong.admin.application.port.out.AdminIpBlockPort;
import com.pickong.admin.domain.vo.AdminAccessEvent;
import com.pickong.admin.domain.vo.AdminLoginFailure;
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

    private final AdminAccessLogPort accessLogs;
    private final AdminIpBlockPort ipBlocks;

    public AdminSessionService(AdminAccountPort admins, AdminAccessLogPort accessLogs, AdminIpBlockPort ipBlocks, Clock clock) {
        this.admins = admins;
        this.accessLogs = accessLogs;
        this.ipBlocks = ipBlocks;
        this.clock = clock;
    }

    @Override
    public AdminLogin authenticate(String username, String password, String clientAddress, String userAgent) {
        if (username == null || username.isBlank() || username.length() > 50 || password == null
                || password.isEmpty() || password.length() > 72 || password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        String accountName = username.strip();
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (ipBlocks.isBlocked(clientAddress, now)) {
            fail(accountName, AdminLoginFailure.BLOCKED_IP, clientAddress, userAgent, now);
            throw new BusinessException(CommonErrorCode.ADMIN_IP_BLOCKED);
        }
        try {
            attempts.acquire(clientAddress, accountName);
        } catch (BusinessException e) {
            fail(accountName, AdminLoginFailure.TOO_MANY_ATTEMPTS, clientAddress, userAgent, now);
            throw e;
        }
        var credentials = admins.findCredentials(accountName);
        String hash = credentials.map(AdminAccountPort.Credentials::passwordHash).orElse(unknownAccountHash);
        boolean matches = passwords.matches(password, hash);
        if (!matches || credentials.isEmpty() || !credentials.get().active()) {
            // 응답은 같은 401이고, 비밀번호가 맞았는데 정지 · 삭제된 계정인지는 기록에서만 구분합니다.
            fail(accountName, matches && credentials.isPresent() ? AdminLoginFailure.INACTIVE_ACCOUNT : AdminLoginFailure.BAD_CREDENTIALS,
                    clientAddress, userAgent, now);
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        AdminAccount account = credentials.get().account();
        admins.recordLogin(account.id(), now);
        accessLogs.append(new AdminAccessLogEntry(account.id(), account.username(), AdminAccessEvent.LOGIN_SUCCESS, null,
                clientAddress, userAgent, now));
        return new AdminLogin(account, credentials.get().sessionVersion());
    }

    @Override
    public void recordLogout(Long adminId, String clientAddress, String userAgent) {
        if (adminId == null) {
            return;
        }
        admins.findUsername(adminId).ifPresent(name -> accessLogs.append(new AdminAccessLogEntry(adminId, name,
                AdminAccessEvent.LOGOUT, null, clientAddress, userAgent, OffsetDateTime.now(clock))));
    }

    /** 실패 기록. 아이디가 맞는 계정이 있으면 그 계정에 붙입니다 */
    private void fail(String accountName, AdminLoginFailure reason, String clientAddress, String userAgent, OffsetDateTime now) {
        Long adminId = admins.findCredentials(accountName).map(found -> found.account().id()).orElse(null);
        accessLogs.append(new AdminAccessLogEntry(adminId, accountName, AdminAccessEvent.LOGIN_FAILURE, reason, clientAddress,
                userAgent, now));
    }

    @Override
    public AdminAccount activeAccount(long adminId) {
        return admins.findActiveAccount(adminId).orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
    }
}
