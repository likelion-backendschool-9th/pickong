package com.pickong.auth.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.auth.domain.model.RefreshToken;
import com.pickong.auth.domain.vo.RawRefreshToken;
import com.pickong.auth.domain.vo.RefreshTokenState;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Refresh Token 도메인 규칙 단위 테스트 (Spring · DB 없이 실행). */
class RefreshTokenDomainTest {

    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-23T00:00:00Z");
    private static final Duration TTL = Duration.ofDays(7);
    private static final Duration ABSOLUTE_TTL = Duration.ofDays(30);

    /** 지금 시작한 새 family의 토큰 */
    private static RefreshToken issueNew() {
        return RefreshToken.issue(1L, "hash", "family-1", NOW, NOW, TTL, ABSOLUTE_TTL);
    }

    @Test
    @DisplayName("새 토큰의 만료는 '지금 + 7일'이다 (재발급 때마다 연장되는 슬라이딩)")
    void issueSetsExpiry() {
        RefreshToken token = issueNew();

        assertThat(token.getExpiresAt()).isEqualTo(NOW.plusDays(7));
        assertThat(token.getRevokedAt()).isNull();
        assertThat(token.getFamily()).isEqualTo("family-1");
        assertThat(token.getFamilyStartedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("재발급한 토큰의 만료는 family 시작 + 최대 수명(30일)을 넘지 않는다 (#553)")
    void expiryCappedBySessionLifetime() {
        OffsetDateTime deadline = NOW.plusDays(30);

        RefreshToken early = RefreshToken.issue(1L, "hash", "family-1", NOW, NOW.plusDays(10), TTL, ABSOLUTE_TTL);
        RefreshToken nearEnd = RefreshToken.issue(1L, "hash", "family-1", NOW, NOW.plusDays(28), TTL, ABSOLUTE_TTL);

        assertThat(early.getExpiresAt()).as("상한이 멀면 슬라이딩 그대로").isEqualTo(NOW.plusDays(17));
        assertThat(nearEnd.getExpiresAt()).as("상한 직전이면 상한까지만").isEqualTo(deadline);
        assertThat(nearEnd.getFamilyStartedAt()).as("시작 시각은 이어받음").isEqualTo(NOW);
    }

    @Test
    @DisplayName("family 시작부터 최대 수명이 지나면 세션이 끝난 것이다 (경계 포함)")
    void sessionEndsAtAbsoluteTtl() {
        RefreshToken token = issueNew();

        assertThat(token.sessionEndedAt(NOW.plusDays(30).minusSeconds(1), ABSOLUTE_TTL)).isFalse();
        assertThat(token.sessionEndedAt(NOW.plusDays(30), ABSOLUTE_TTL)).isTrue();
    }

    @Test
    @DisplayName("만료 전에는 ACTIVE, 만료 시각부터는 EXPIRED")
    void activeUntilExpiry() {
        RefreshToken token = issueNew();

        assertThat(token.stateAt(NOW.plusDays(6))).isEqualTo(RefreshTokenState.ACTIVE);
        assertThat(token.stateAt(NOW.plusDays(7))).isEqualTo(RefreshTokenState.EXPIRED);
    }

    @Test
    @DisplayName("폐기된 토큰은 만료됐더라도 REUSED(탈취 의심)로 본다")
    void revokedIsReusedEvenIfExpired() {
        RefreshToken revoked = RefreshToken.builder()
                .userId(1L).tokenHash("hash").family("family-1").familyStartedAt(NOW)
                .expiresAt(NOW.plusDays(7)).revokedAt(NOW).createdAt(NOW)
                .build();

        assertThat(revoked.stateAt(NOW.plusMinutes(1))).isEqualTo(RefreshTokenState.REUSED);
        assertThat(revoked.stateAt(NOW.plusDays(30))).isEqualTo(RefreshTokenState.REUSED);
    }

    @Test
    @DisplayName("폐기된 지 유예 시간(30초)이 안 지났을 때만 재시도로 볼 수 있다")
    void revokedWithinGrace() {
        Duration grace = Duration.ofSeconds(30);
        RefreshToken revoked = RefreshToken.builder()
                .userId(1L).tokenHash("hash").family("family-1").familyStartedAt(NOW)
                .expiresAt(NOW.plusDays(7)).revokedAt(NOW).createdAt(NOW)
                .build();

        assertThat(revoked.revokedWithin(NOW, grace)).isTrue();
        assertThat(revoked.revokedWithin(NOW.plusSeconds(29), grace)).isTrue();
        assertThat(revoked.revokedWithin(NOW.plusSeconds(30), grace)).as("경계부터는 유예 밖").isFalse();
        assertThat(issueNew().revokedWithin(NOW, grace))
                .as("폐기되지 않은 토큰").isFalse();
    }

    @Test
    @DisplayName("원문은 매번 다르고(256비트 랜덤), 해시는 같은 원문이면 항상 같다(SHA-256, 64자)")
    void rawTokenAndHash() {
        Set<String> values = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            values.add(RawRefreshToken.generate().value());
        }
        assertThat(values).hasSize(100);

        RawRefreshToken raw = RawRefreshToken.generate();
        assertThat(raw.value()).hasSize(43);
        assertThat(raw.hash()).hasSize(64).matches("[0-9a-f]+").isEqualTo(new RawRefreshToken(raw.value()).hash());
        assertThat(raw.hash()).isNotEqualTo(RawRefreshToken.generate().hash());
    }
}
