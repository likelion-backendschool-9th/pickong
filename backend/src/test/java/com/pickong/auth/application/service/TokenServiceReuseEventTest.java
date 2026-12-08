package com.pickong.auth.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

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
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

/** 재사용 · 유예 재발급 때 원인에 맞는 집계 이벤트가 나가는지 (#540, DB 없이 Mockito). */
@ExtendWith(MockitoExtension.class)
class TokenServiceReuseEventTest {

    private static final Instant NOW = Instant.parse("2026-12-08T03:00:00Z");
    private static final OffsetDateTime NOW_ODT = NOW.atOffset(ZoneOffset.UTC);
    private static final String RAW = RawRefreshToken.generate().value();

    @Mock
    RefreshTokenPersistencePort refreshTokens;
    @Mock
    TokenIssuerPort tokenIssuer;
    @Mock
    UserAccountUseCase userAccount;
    @Mock
    ApplicationEventPublisher events;

    private TokenService service;

    @BeforeEach
    void setUp() {
        service = new TokenService(refreshTokens, tokenIssuer, userAccount, new RefreshTokenProperties(null, null, null, null),
                Clock.fixed(NOW, ZoneOffset.UTC), events);
        lenient().when(tokenIssuer.issueAccessToken(any())).thenReturn("access");
        lenient().when(userAccount.canLoginForUpdate(any())).thenReturn(true);
    }

    /** 요청에 실려 온 토큰. revokedSecondsAgo가 null이면 아직 폐기되지 않은 토큰 */
    private RefreshToken sent(Integer revokedSecondsAgo) {
        RefreshToken token = RefreshToken.builder().id(1L).userId(7L).tokenHash(new RawRefreshToken(RAW).hash())
                .family("family-1").familyStartedAt(NOW_ODT.minusDays(1)).expiresAt(NOW_ODT.plusDays(7)).createdAt(NOW_ODT.minusDays(1))
                .revokedAt(revokedSecondsAgo == null ? null : NOW_ODT.minusSeconds(revokedSecondsAgo))
                .build();
        given(refreshTokens.findByTokenHash(token.getTokenHash())).willReturn(Optional.of(token));
        return token;
    }

    private static RefreshToken active() {
        return RefreshToken.builder().id(2L).userId(7L).tokenHash("latest").family("family-1").familyStartedAt(NOW_ODT.minusDays(1))
                .expiresAt(NOW_ODT.plusDays(7)).createdAt(NOW_ODT).build();
    }

    private RefreshTokenReuseObservedEvent published() {
        ArgumentCaptor<RefreshTokenReuseObservedEvent> captor = ArgumentCaptor.forClass(RefreshTokenReuseObservedEvent.class);
        verify(events).publishEvent(captor.capture());
        return captor.getValue();
    }

    private void assertReused() {
        assertThatThrownBy(() -> service.refresh(RAW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(AuthErrorCode.REFRESH_TOKEN_REUSED));
    }

    @Test
    @DisplayName("유예(30초)가 지난 재사용: REVOKED · GRACE_EXPIRED, 경과 초를 담는다")
    void graceExpired() {
        sent(31);

        assertReused();

        assertThat(published()).isEqualTo(new RefreshTokenReuseObservedEvent(Outcome.REVOKED, Reason.GRACE_EXPIRED, 31, NOW));
    }

    @Test
    @DisplayName("유예 안이지만 family에 살아 있는 토큰이 없음(로그아웃 등): REVOKED · SESSION_ENDED")
    void sessionEnded() {
        sent(10);
        given(refreshTokens.findActiveByFamily("family-1")).willReturn(Optional.empty());

        assertReused();

        assertThat(published()).isEqualTo(new RefreshTokenReuseObservedEvent(Outcome.REVOKED, Reason.SESSION_ENDED, 10, NOW));
    }

    @Test
    @DisplayName("잠그는 사이 다른 재시도가 먼저 바꿈: REVOKED · CONCURRENT")
    void concurrentRevoked() {
        sent(5);
        given(refreshTokens.findActiveByFamily("family-1")).willReturn(Optional.of(active()), Optional.empty());

        assertReused();

        assertThat(published()).isEqualTo(new RefreshTokenReuseObservedEvent(Outcome.REVOKED, Reason.CONCURRENT, 5, NOW));
    }

    @Test
    @DisplayName("살아 있는 토큰 폐기에 실패해도 REVOKED · CONCURRENT")
    void concurrentRevokeFailed() {
        sent(5);
        given(refreshTokens.findActiveByFamily("family-1")).willReturn(Optional.of(active()));
        given(refreshTokens.revokeIfActive(eq(2L), any())).willReturn(false);

        assertReused();

        assertThat(published().reason()).isEqualTo(Reason.CONCURRENT);
    }

    @Test
    @DisplayName("유예 안의 재시도로 재발급: GRACE_RETRY · WITHIN_GRACE")
    void withinGrace() {
        sent(12);
        given(refreshTokens.findActiveByFamily("family-1")).willReturn(Optional.of(active()));
        given(refreshTokens.revokeIfActive(eq(2L), any())).willReturn(true);

        assertThat(service.refresh(RAW).accessToken()).isEqualTo("access");

        assertThat(published()).isEqualTo(new RefreshTokenReuseObservedEvent(Outcome.GRACE_RETRY, Reason.WITHIN_GRACE, 12, NOW));
    }

    @Test
    @DisplayName("같은 토큰이 동시에 와서 재시도로 재발급: GRACE_RETRY · CONCURRENT, 경과 0초")
    void concurrentRetry() {
        sent(null);
        given(refreshTokens.revokeIfActive(eq(1L), any())).willReturn(false);
        given(refreshTokens.findActiveByFamily("family-1")).willReturn(Optional.of(active()));
        given(refreshTokens.revokeIfActive(eq(2L), any())).willReturn(true);

        service.refresh(RAW);

        assertThat(published()).isEqualTo(new RefreshTokenReuseObservedEvent(Outcome.GRACE_RETRY, Reason.CONCURRENT, 0, NOW));
    }

    @Test
    @DisplayName("보통의 재발급에서는 이벤트가 나가지 않는다")
    void normalRefreshPublishesNothing() {
        sent(null);
        given(refreshTokens.revokeIfActive(anyLong(), any())).willReturn(true);

        service.refresh(RAW);

        verify(events, never()).publishEvent(any(Object.class));
    }
}
