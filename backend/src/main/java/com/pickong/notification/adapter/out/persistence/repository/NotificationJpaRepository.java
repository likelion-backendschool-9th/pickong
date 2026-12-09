package com.pickong.notification.adapter.out.persistence.repository;

import com.pickong.notification.adapter.out.persistence.entity.NotificationJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationJpaRepository extends JpaRepository<NotificationJpaEntity, Long> {

    /**
     * 알림을 넣습니다. 팔로우 · 좋아요 · 일정 알림은 같은 (받는 사람, 종류, 한 사람, 대상)이 이미 있으면 넣지 않습니다
     * (ux_notifications_once). '있는지 보고 넣기'는 동시에 온 두 요청이 둘 다 넣으려다 한쪽이 오류가 나므로 한 문장으로.
     * ON CONFLICT는 JPQL에 없어 native입니다. 새 id가 푸시에 필요해 RETURNING으로 받으므로(#383) 결과를 읽는 쿼리로 둡니다
     * (@Modifying은 바꾼 행 수만 돌려줌).
     *
     * @return 넣은 알림 id. 이미 있어 넣지 않았으면 null
     */
    @Query(value = """
            INSERT INTO notifications (user_id, type, actor_id, target_type, target_id)
            VALUES (:userId, :type, :actorId, :targetType, :targetId)
            ON CONFLICT (user_id, type, actor_id, target_type, target_id)
                WHERE type IN ('FOLLOW', 'FEED_LIKE', 'COMMENT_LIKE', 'PLAN_REMINDER')
                DO NOTHING
            RETURNING id
            """, nativeQuery = true)
    Long insertOnce(@Param("userId") long userId, @Param("type") String type, @Param("actorId") Long actorId,
                   @Param("targetType") String targetType, @Param("targetId") Long targetId);

    /** 내 알림이면 읽음으로 (이미 읽었으면 읽은 시각은 그대로). 바꾼 행 수 = 내 알림인지 */
    @Modifying
    @Query(value = """
            UPDATE notifications SET is_read = TRUE, read_at = COALESCE(read_at, now())
             WHERE id = :id AND user_id = :userId
            """, nativeQuery = true)
    int markRead(@Param("userId") long userId, @Param("id") long id);

    @Modifying
    @Query(value = "UPDATE notifications SET is_read = TRUE, read_at = now() WHERE user_id = :userId AND is_read = FALSE",
            nativeQuery = true)
    int markAllRead(@Param("userId") long userId);

    @Modifying
    @Query(value = """
            DELETE FROM notifications
             WHERE user_id = :userId AND type = 'PLAN_REMINDER' AND target_type = 'PLAN' AND target_id = :planId
            """, nativeQuery = true)
    int deletePlanReminder(@Param("userId") long userId, @Param("planId") long planId);

    @Modifying
    @Query(value = "DELETE FROM notifications WHERE user_id = :userId OR actor_id = :userId", nativeQuery = true)
    int deleteAllOf(@Param("userId") long userId);
}
