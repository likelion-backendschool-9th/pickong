package com.pickong.auth.domain.model;

import com.pickong.auth.domain.vo.RefreshTokenState;
import java.time.Duration;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

/**
 * 리프레시 토큰 애그리거트. 만료 · 폐기 · 로테이션, 재사용이 감지되면 같은 family 전체를 폐기합니다.
 * <p>
 * <b>family</b>: 한 번의 로그인에서 시작해 로테이션으로 이어진 토큰 묶음(= 기기 하나의 로그인 세션).
 * 로그아웃 · 재사용 감지는 family 단위로 폐기합니다.
 * <p>
 * <b>로테이션</b>: 재발급할 때마다 쓴 토큰은 폐기(revokedAt 기록)하고 같은 family로 새 토큰을 만듭니다.
 * 그래서 폐기된 토큰이 다시 오면 "누군가 복사해 둔 토큰"으로 판단할 수 있습니다.
 */
@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class RefreshToken {
    private Long id;
    private Long userId;
    /** 원문이 아닌 SHA-256 해시 */
    private String tokenHash;
    private String family;
    /** family가 시작된 시각(첫 로그인). 로테이션해도 이어받아서, 세션 최대 수명(#553)의 기준이 됩니다 */
    private OffsetDateTime familyStartedAt;
    private OffsetDateTime expiresAt;
    /** 폐기 시각. 로테이션으로 바뀌었거나 로그아웃 · 재사용 감지로 폐기되면 값이 있음 */
    private OffsetDateTime revokedAt;
    private OffsetDateTime createdAt;

    /**
     * 새 토큰을 만듭니다. 로그인할 때는 새 family로(시작 = 지금), 재발급할 때는 이전 토큰의 family와 시작 시각을 이어받아 만듭니다.
     * 만료는 '지금 + 수명'이라 재발급할 때마다 연장되지만(슬라이딩), 'family 시작 + 최대 수명'을 넘지 않습니다(#553).
     * 그래서 탈취된 토큰을 계속 재발급해도 세션을 끝없이 늘릴 수 없고, 쿠키도 그때 함께 만료됩니다.
     */
    public static RefreshToken issue(Long userId, String tokenHash, String family, OffsetDateTime familyStartedAt,
                                     OffsetDateTime now, Duration ttl, Duration absoluteTtl) {
        OffsetDateTime sliding = now.plus(ttl);
        OffsetDateTime deadline = familyStartedAt.plus(absoluteTtl);
        return RefreshToken.builder()
                .userId(userId)
                .tokenHash(tokenHash)
                .family(family)
                .familyStartedAt(familyStartedAt)
                .expiresAt(sliding.isBefore(deadline) ? sliding : deadline)
                .createdAt(now)
                .build();
    }

    /**
     * 세션 최대 수명이 지났는지(#553). 지났으면 재발급하지 않고 다시 로그인하게 합니다.
     * 새 토큰은 만료가 이 시각을 넘지 않지만, 이 규칙 전에 발급된 토큰은 넘을 수 있어 재발급할 때 따로 확인합니다.
     */
    public boolean sessionEndedAt(OffsetDateTime now, Duration absoluteTtl) {
        return !now.isBefore(familyStartedAt.plus(absoluteTtl));
    }

    /**
     * 이 토큰을 지금 쓸 수 있는지 판단합니다.
     * 폐기 여부를 만료보다 먼저 봅니다. 폐기된 토큰이 오면 만료됐더라도 재사용(탈취 의심)으로 처리해야 하기 때문입니다.
     */
    public RefreshTokenState stateAt(OffsetDateTime now) {
        if (revokedAt != null) {
            return RefreshTokenState.REUSED;
        }
        if (!now.isBefore(expiresAt)) {
            return RefreshTokenState.EXPIRED;
        }
        return RefreshTokenState.ACTIVE;
    }

    /**
     * 폐기된 지 유예 시간이 안 지났는지. 맞으면 재발급 응답을 못 받은 클라이언트의 재시도일 수 있어,
     * 세션을 바로 폐기하지 않고 같은 family의 최신 토큰으로 다시 로테이션할 수 있습니다.
     */
    public boolean revokedWithin(OffsetDateTime now, Duration grace) {
        return revokedAt != null && now.isBefore(revokedAt.plus(grace));
    }
}
