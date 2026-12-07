package com.pickong.user.adapter.out.persistence.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * user_settings 테이블 JPA 엔티티 (V37 · V50 · V202612070229). 1:1 테이블로 PK = FK (user_id).
 * 읽기 전용으로 쓰고, 저장은 동시 요청에도 안전한 native upsert({@code UserSettingsJpaRepository.upsertNotificationSettings}
 * · {@code upsertMapSettings} · {@code upsertDefaultVisibility})로 합니다.
 * ERD의 다른 컬럼 중 아직 쓰지 않는 컬럼은 두지 않습니다.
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

    /** 일정 알림 날 DAY_BEFORE | SAME_DAY (#479, CHECK 제약) */
    @Column(name = "plan_reminder_day", nullable = false, length = 10)
    private String planReminderDay;

    /** 일정 알림 정각 6~23 (한국 시간, #479, CHECK 제약) */
    @Column(name = "plan_reminder_hour", nullable = false)
    private short planReminderHour;

    /** 지도 표시 범위 MINE_AND_FEED | ALL | MINE_ONLY (V50, CHECK 제약, #300) */
    @Column(name = "map_scope", nullable = false, length = 20)
    private String mapScope;

    /** 새 게시물의 기본 공개 범위 PUBLIC | FOLLOWERS | PRIVATE (#482, CHECK 제약) */
    @Column(name = "default_feed_visibility", nullable = false, length = 20)
    private String defaultFeedVisibility;

    /** 새 컬렉션의 기본 공개 범위 PUBLIC | FOLLOWERS | PRIVATE (#482, CHECK 제약) */
    @Column(name = "default_collection_visibility", nullable = false, length = 20)
    private String defaultCollectionVisibility;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;
}
