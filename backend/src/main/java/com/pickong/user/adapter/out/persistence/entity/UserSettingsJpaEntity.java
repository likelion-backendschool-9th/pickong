package com.pickong.user.adapter.out.persistence.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * user_settings 테이블 JPA 엔티티 (V37 · V41). 1:1 테이블로 PK = FK (user_id).
 * 읽기 전용으로 쓰고, 저장은 동시 요청에도 안전한 native upsert({@code UserSettingsJpaRepository.upsertNotificationSettings}
 * · {@code upsertMapSettings})로 합니다.
 * ERD의 {@code map_scope}(내 지도에 어떤 장소를 볼지) 등 아직 쓰지 않는 컬럼은 두지 않습니다.
 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "user_settings")
public class UserSettingsJpaEntity {

    /** PK = FK (users.id) */
    @Id
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "push_enabled", nullable = false)
    private boolean pushEnabled;

    @Column(name = "notification_feed_like", nullable = false)
    private boolean notificationFeedLike;

    @Column(name = "notification_comment", nullable = false)
    private boolean notificationComment;

    @Column(name = "notification_follow", nullable = false)
    private boolean notificationFollow;

    @Column(name = "notification_message", nullable = false)
    private boolean notificationMessage;

    @Column(name = "notification_plan_reminder", nullable = false)
    private boolean notificationPlanReminder;

    /** 지도 공개 범위 PUBLIC | PRIVATE (V41, CHECK 제약) */
    @Column(name = "map_visibility", nullable = false, length = 10)
    private String mapVisibility;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
