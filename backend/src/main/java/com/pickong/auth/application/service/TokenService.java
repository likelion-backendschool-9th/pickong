package com.pickong.auth.application.service;

import com.pickong.auth.application.dto.IssuedTokens;
import com.pickong.auth.application.port.in.TokenUseCase;
import com.pickong.auth.application.port.out.RefreshTokenPersistencePort;
import com.pickong.auth.application.port.out.TokenIssuerPort;
import com.pickong.auth.domain.AuthErrorCode;
import com.pickong.auth.domain.event.RefreshTokenReuseObservedEvent;
import com.pickong.auth.domain.event.RefreshTokenReuseObservedEvent.Outcome;
import com.pickong.auth.domain.event.RefreshTokenReuseObservedEvent.Reason;
import com.pickong.auth.domain.model.RefreshToken;
import com.pickong.auth.domain.vo.RawRefreshToken;
import com.pickong.common.error.BusinessException;
import com.pickong.user.application.port.in.UserAccountUseCase;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 로그인 세션(Access · Refresh Token) 발급 · 재발급 · 로그아웃.
 */
@Service
@EnableConfigurationProperties(RefreshTokenProperties.class)
public class TokenService implements TokenUseCase {

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);

    private final RefreshTokenPersistencePort refreshTokens;
    private final TokenIssuerPort tokenIssuer;
    private final UserAccountUseCase userAccount;
    private final RefreshTokenProperties properties;
    private final Clock clock;
    private final ApplicationEventPublisher events;

    public TokenService(RefreshTokenPersistencePort refreshTokens, TokenIssuerPort tokenIssuer,
            UserAccountUseCase userAccount, RefreshTokenProperties properties, Clock clock,
            ApplicationEventPublisher events) {
        this.refreshTokens = refreshTokens;
        this.tokenIssuer = tokenIssuer;
        this.userAccount = userAccount;
        this.properties = properties;
        this.clock = clock;
        this.events = events;
    }

    /**
     * 로그인할 때 새 세션을 만듭니다. family를 새로 만들어서, 이 기기의 세션을 다른 기기와 따로 관리합니다.
     */
    @Override
    @Transactional
    public IssuedTokens issue(Long userId) {
        if (!userAccount.canLoginForUpdate(userId)) throw new BusinessException(AuthErrorCode.ACCOUNT_UNAVAILABLE);
        OffsetDateTime now = now();
        return issueInFamily(userId, UUID.randomUUID().toString(), now, now);
    }

    /**
     * Refresh Token으로 재발급합니다. 순서대로:
     * <ol>
     *   <li>토큰을 DB에서 찾는다 (없으면 401)</li>
     *   <li>상태 확인: 만료 → 401 / 이미 폐기된 토큰 → 아래 '재시도 유예'로 판단</li>
     *   <li>세션 최대 수명(#553)이 지났으면 401 (만료와 같은 INVALID_REFRESH_TOKEN, 다시 로그인)</li>
     *   <li>사용자 행을 잠근다. 정지 · 탈퇴 상태면 모든 기기의 토큰을 폐기하고 401</li>
     *   <li>이 토큰을 폐기한다. 동시에 같은 토큰으로 온 다른 요청이 먼저 폐기했다면 재시도로 처리한다</li>
     *   <li>같은 family로 새 토큰 쌍을 발급한다 (만료는 다시 7일로 연장, 단 세션 최대 수명을 넘지 않음)</li>
     * </ol>
     * <b>재시도 유예(#515):</b> 서버는 로테이션을 끝냈는데 응답(Set-Cookie)이 브라우저에 반영되기 전에 연결이 끊기면
     * (모바일에서 앱 전환 · 새로고침 · 네트워크 전환), 클라이언트는 옛 토큰을 다시 보냅니다. 폐기된 지 {@code reuseGrace}가
     * 안 지났고 그 family에 살아 있는 토큰이 있으면, 탈취가 아니라 재시도로 보고 그 토큰을 폐기한 뒤 새 토큰을 발급합니다.
     * 유예가 지났거나 family가 이미 폐기됐으면(로그아웃 · 재사용 감지 · 제재) 지금처럼 세션 전체를 폐기합니다.
     * <p>
     * <b>noRollbackFor:</b> 재사용 · 정지로 세션을 폐기한 뒤 401 예외를 던지는데, 기본 설정이면 예외 때문에
     * 폐기까지 롤백됩니다. 폐기는 반드시 남아야 하므로 BusinessException에서는 롤백하지 않습니다.
     * 그래서 재사용 집계 이벤트(#540)도 401과 함께 커밋 후에 나갑니다.
     */
    @Override
    @Transactional(noRollbackFor = BusinessException.class)
    public IssuedTokens refresh(String rawRefreshToken) {
        OffsetDateTime now = now();
        RefreshToken token = refreshTokens.findByTokenHash(new RawRefreshToken(rawRefreshToken).hash())
                .orElseThrow(() -> new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN));

        switch (token.stateAt(now)) {
            case EXPIRED -> throw new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN);
            case REUSED -> {
                if (!token.revokedWithin(now, properties.reuseGrace())) {
                    throw revokeReusedSession(token, now, Reason.GRACE_EXPIRED);
                }
                return retryRotation(token, now, Reason.WITHIN_GRACE);
            }
            case ACTIVE -> { }
        }

        rejectIfSessionEnded(token, now);
        lockAvailableUser(token.getUserId(), now);
        if (!refreshTokens.revokeIfActive(token.getId(), now)) {
            // 같은 토큰으로 동시에 온 다른 요청이 방금 로테이션했습니다. 같은 클라이언트의 재시도로 봅니다.
            return retryRotation(token, now, Reason.CONCURRENT);
        }
        return issueInFamily(token.getUserId(), token.getFamily(), token.getFamilyStartedAt(), now);
    }

    /**
     * 세션 최대 수명(#553)이 지났으면 재발급하지 않습니다. 만료와 같은 401 INVALID_REFRESH_TOKEN이라 프론트는 로그인 화면으로 갑니다.
     * 세션을 따로 폐기하지 않습니다. 이 family의 토큰은 만료가 지나면 정리 작업이 지웁니다.
     */
    private void rejectIfSessionEnded(RefreshToken token, OffsetDateTime now) {
        if (token.sessionEndedAt(now, properties.absoluteTtl())) {
            throw new BusinessException(AuthErrorCode.INVALID_REFRESH_TOKEN);
        }
    }

    /**
     * 유예 시간 안에 다시 온 옛 토큰: family의 살아 있는 토큰을 폐기하고 새 토큰을 발급합니다.
     * 살아 있는 토큰이 없으면 로그아웃 · 재사용 감지 · 제재로 세션이 끝난 것이므로 재사용으로 처리합니다.
     * <p>
     * 활성 토큰은 사용자 행을 잠근 뒤 다시 읽습니다. 같은 옛 토큰으로 재시도가 동시에 오면 앞 요청이 그사이
     * 로테이션했을 수 있어서, 잠금 전에 읽은 토큰으로 폐기하면 뒤 요청이 실패해 세션이 끝나 버리기 때문입니다.
     */
    private IssuedTokens retryRotation(RefreshToken token, OffsetDateTime now, Reason reason) {
        // 유예 재시도라도 세션 최대 수명은 넘길 수 없습니다(#553). 재사용 판단(유예 초과)은 이보다 먼저 끝났습니다.
        rejectIfSessionEnded(token, now);
        // 세션이 이미 끝났으면 계정 상태와 관계없이 재사용으로 처리합니다. (잠그지 않는 읽기라 잠금 순서와 무관)
        if (refreshTokens.findActiveByFamily(token.getFamily()).isEmpty()) {
            throw revokeReusedSession(token, now, Reason.SESSION_ENDED);
        }
        lockAvailableUser(token.getUserId(), now);
        // 잠그는 동안 같은 토큰의 다른 재시도가 먼저 바꿨으면 실패합니다.
        RefreshToken current = refreshTokens.findActiveByFamily(token.getFamily())
                .orElseThrow(() -> revokeReusedSession(token, now, Reason.CONCURRENT));
        if (!refreshTokens.revokeIfActive(current.getId(), now)) {
            throw revokeReusedSession(token, now, Reason.CONCURRENT);
        }
        long sinceRevoked = sinceRevokedSeconds(token, now);
        log.info("Refresh Token 재시도 유예로 재발급 reason={} userId={} family={} sinceRevokedSeconds={}",
                reason, token.getUserId(), token.getFamily(), sinceRevoked);
        publishReuse(Outcome.GRACE_RETRY, reason, sinceRevoked, now);
        return issueInFamily(token.getUserId(), token.getFamily(), token.getFamilyStartedAt(), now);
    }

    /** 제재와 동일하게 사용자 → Refresh Token 순서로 잠급니다. 정지 · 탈퇴 상태면 모든 기기의 토큰을 폐기하고 401. */
    private void lockAvailableUser(Long userId, OffsetDateTime now) {
        if (!userAccount.canLoginForUpdate(userId)) {
            refreshTokens.revokeAllByUserId(userId, now);
            throw new BusinessException(AuthErrorCode.ACCOUNT_UNAVAILABLE);
        }
    }

    /**
     * 재사용(탈취 의심)으로 세션(family) 전체를 폐기하고, 던질 예외를 돌려줍니다(호출하는 쪽에서 throw).
     * 원인 확인을 위해 원인과 폐기 후 경과 시간을 로그 · 집계 이벤트로 남깁니다(토큰 원문 · 해시는 남기지 않음).
     */
    private BusinessException revokeReusedSession(RefreshToken token, OffsetDateTime now, Reason reason) {
        long sinceRevoked = sinceRevokedSeconds(token, now);
        log.warn("Refresh Token 재사용 감지로 세션 폐기 reason={} userId={} family={} sinceRevokedSeconds={}",
                reason, token.getUserId(), token.getFamily(), sinceRevoked);
        refreshTokens.revokeFamily(token.getFamily(), now);
        publishReuse(Outcome.REVOKED, reason, sinceRevoked, now);
        return new BusinessException(AuthErrorCode.REFRESH_TOKEN_REUSED);
    }

    /** 다시 온 토큰이 폐기된 뒤 지난 초. 동시에 온 요청이라 폐기 전에 읽은 토큰이면 0 */
    private static long sinceRevokedSeconds(RefreshToken token, OffsetDateTime now) {
        return token.getRevokedAt() == null ? 0 : Duration.between(token.getRevokedAt(), now).toSeconds();
    }

    /** 재사용 집계 이벤트(#540). 커밋 후 monitoring이 받습니다. 집계가 실패해도 재발급 결과에는 영향이 없습니다. */
    private void publishReuse(Outcome outcome, Reason reason, long sinceRevokedSeconds, OffsetDateTime now) {
        events.publishEvent(new RefreshTokenReuseObservedEvent(outcome, reason, sinceRevokedSeconds, now.toInstant()));
    }

    /**
     * 이 기기의 세션(family)만 폐기합니다. 다른 기기의 세션은 그대로입니다.
     * 이미 로그아웃했거나 쿠키가 깨졌어도 오류 없이 끝나서, 로그아웃 버튼을 여러 번 눌러도 안전합니다.
     */
    @Override
    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokens.findByTokenHash(new RawRefreshToken(rawRefreshToken).hash())
                .ifPresent(token -> refreshTokens.revokeFamily(token.getFamily(), now()));
    }

    /** 새 Refresh Token(원문은 응답 쿠키로, 해시는 DB로)과 Access Token을 만듭니다. 쿠키 수명은 토큰의 실제 만료에 맞춥니다. */
    private IssuedTokens issueInFamily(Long userId, String family, OffsetDateTime familyStartedAt, OffsetDateTime now) {
        RawRefreshToken raw = RawRefreshToken.generate();
        RefreshToken token = RefreshToken.issue(userId, raw.hash(), family, familyStartedAt, now,
                properties.ttl(), properties.absoluteTtl());
        refreshTokens.save(token);
        return new IssuedTokens(tokenIssuer.issueAccessToken(userId), raw.value(), Duration.between(now, token.getExpiresAt()));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    /**
     * 기준 시각 = 지금 - 보관 기간. 만료 시각이 그보다 이전인 행만 지웁니다.
     * 만료 전의 폐기된 토큰은 남겨 두므로, 탈취된 옛 토큰이 다시 오면 여전히 재사용으로 감지됩니다.
     * 만료가 지나면 그 토큰은 어차피 쓸 수 없어서, 지워도 잃는 것은 재사용 '알림'뿐입니다.
     */
    @Override
    @Transactional
    public int deleteExpiredTokens() {
        return refreshTokens.deleteExpiredBefore(now().minus(properties.cleanupRetention()));
    }

    @Override
    @Transactional
    public void revokeAllSessions(Long userId) {
        refreshTokens.revokeAllByUserId(userId, now());
    }

    @Override
    @Transactional
    public void deleteAllTokens(Long userId) {
        refreshTokens.deleteAllByUserId(userId);
    }
}
