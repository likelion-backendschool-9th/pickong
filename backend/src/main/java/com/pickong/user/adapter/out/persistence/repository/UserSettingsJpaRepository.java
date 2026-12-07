package com.pickong.user.adapter.out.persistence.repository;

import com.pickong.user.adapter.out.persistence.entity.UserSettingsJpaEntity;
import java.time.OffsetDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserSettingsJpaRepository extends JpaRepository<UserSettingsJpaEntity, Long> {

    /**
     * 알림 설정을 저장합니다. 행이 없으면 만들고, 있으면 알림 컬럼만 바꿉니다.
     * '찾고 없으면 넣기'로 하면 처음 저장하는 요청 두 개가 동시에 와서 둘 다 넣으려다 한쪽이 PK 오류가 나므로,
     * 한 문장(ON CONFLICT)으로 처리합니다. 나중 요청의 값이 남습니다. (ON CONFLICT는 JPQL에 없어 native)
     */
    @Modifying(clearAutomatically = true)
    @Query(value = """
            INSERT INTO user_settings (user_id, push_enabled, notification_feed_like, notification_comment, notification_follow,
                                       notification_message, notification_plan_reminder, plan_reminder_day, plan_reminder_hour,
                                       updated_at)
            VALUES (:userId, :pushEnabled, :like, :comment, :follow, :message, :planReminder, :planReminderDay,
                    :planReminderHour, :updatedAt)
            ON CONFLICT (user_id) DO UPDATE SET
                push_enabled = EXCLUDED.push_enabled,
                notification_feed_like = EXCLUDED.notification_feed_like,
                notification_comment = EXCLUDED.notification_comment,
                notification_follow = EXCLUDED.notification_follow,
                notification_message = EXCLUDED.notification_message,
                notification_plan_reminder = EXCLUDED.notification_plan_reminder,
                plan_reminder_day = EXCLUDED.plan_reminder_day,
                plan_reminder_hour = EXCLUDED.plan_reminder_hour,
                updated_at = EXCLUDED.updated_at
            """, nativeQuery = true)
    void upsertNotificationSettings(@Param("userId") Long userId,
                                    @Param("pushEnabled") boolean pushEnabled,
                                    @Param("like") boolean like,
                                    @Param("comment") boolean comment,
                                    @Param("follow") boolean follow,
                                    @Param("message") boolean message,
                                    @Param("planReminder") boolean planReminder,
                                    @Param("planReminderDay") String planReminderDay,
                                    @Param("planReminderHour") int planReminderHour,
                                    @Param("updatedAt") OffsetDateTime updatedAt);

    /**
     * 지도 설정을 저장합니다. 행이 없으면 만들고(알림 컬럼은 기본값), 있으면 지도 표시 범위만 바꿉니다 (#300).
     * 알림 설정과 같은 이유로 한 문장(ON CONFLICT)으로 처리합니다.
     */
    @Modifying(clearAutomatically = true)
    @Query(value = """
            INSERT INTO user_settings (user_id, map_scope, updated_at)
            VALUES (:userId, :mapScope, :updatedAt)
            ON CONFLICT (user_id) DO UPDATE SET
                map_scope = EXCLUDED.map_scope,
                updated_at = EXCLUDED.updated_at
            """, nativeQuery = true)
    void upsertMapSettings(@Param("userId") Long userId,
                           @Param("mapScope") String mapScope,
                           @Param("updatedAt") OffsetDateTime updatedAt);

    /**
     * 기본 공개 범위를 저장합니다 (#482). 행이 없으면 만들고(다른 컬럼은 기본값), 있으면 기본 공개 범위 두 컬럼만 바꿉니다.
     * 알림 설정과 같은 이유로 한 문장(ON CONFLICT)으로 처리합니다.
     */
    @Modifying(clearAutomatically = true)
    @Query(value = """
            INSERT INTO user_settings (user_id, default_feed_visibility, default_collection_visibility, updated_at)
            VALUES (:userId, :post, :collection, :updatedAt)
            ON CONFLICT (user_id) DO UPDATE SET
                default_feed_visibility = EXCLUDED.default_feed_visibility,
                default_collection_visibility = EXCLUDED.default_collection_visibility,
                updated_at = EXCLUDED.updated_at
            """, nativeQuery = true)
    void upsertDefaultVisibility(@Param("userId") Long userId,
                                 @Param("post") String post,
                                 @Param("collection") String collection,
                                 @Param("updatedAt") OffsetDateTime updatedAt);
}
