package com.pickong.notification.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * user_devices 테이블 JPA 엔티티 (V57, #383). 푸시를 받는 기기 하나 = FCM 토큰 하나.
 * 넣기 · 바꾸기는 토큰 기준 한 문장(UserDeviceJpaRepository.upsert)이라 이 엔티티로 저장하지 않고 읽기만 합니다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "user_devices")
public class UserDeviceJpaEntity {

    @Id
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** FCM 토큰 (UNIQUE). 응답에 내보내지 않습니다 */
    @Column(name = "device_token", nullable = false, length = 1024)
    private String deviceToken;

    /** DevicePlatform 이름 (V57 CHECK) */
    @Column(name = "platform", nullable = false, length = 10)
    private String platform;

    @Column(name = "name", nullable = false, length = 50)
    private String name;

    @Column(name = "push_enabled", nullable = false)
    private boolean pushEnabled;

    @Column(name = "last_active_at", nullable = false)
    private OffsetDateTime lastActiveAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}
