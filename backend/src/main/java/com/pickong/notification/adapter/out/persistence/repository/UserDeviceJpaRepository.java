package com.pickong.notification.adapter.out.persistence.repository;

import com.pickong.notification.adapter.out.persistence.entity.UserDeviceJpaEntity;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface UserDeviceJpaRepository extends JpaRepository<UserDeviceJpaEntity, Long> {

    List<UserDeviceJpaEntity> findByUserIdOrderByLastActiveAtDescIdDesc(Long userId);

    Optional<UserDeviceJpaEntity> findByDeviceToken(String deviceToken);

    Optional<UserDeviceJpaEntity> findByIdAndUserId(Long id, Long userId);

    /**
     * 토큰 기준으로 넣거나 바꿉니다. '있는지 보고 넣기'는 같은 토큰이 동시에 오면 한쪽이 UNIQUE 오류가 나므로 한 문장으로 합니다.
     * SET 안의 user_devices.* 는 바꾸기 전 값이라, 내 기기였는지는 순서와 상관없이 원래 주인과 비교합니다.
     * 내 기기면 기기별 푸시 · 등록 시각을 그대로 두고, 다른 회원의 기기면 옮기면서 켜고 등록 시각을 지금으로 바꿉니다.
     */
    @Modifying
    @Query(value = """
            INSERT INTO user_devices (user_id, device_token, platform, name, push_enabled, last_active_at, created_at)
            VALUES (:userId, :token, :platform, :name, TRUE, :now, :now)
            ON CONFLICT (device_token) DO UPDATE SET
                push_enabled = CASE WHEN user_devices.user_id = EXCLUDED.user_id
                                    THEN user_devices.push_enabled ELSE TRUE END,
                created_at = CASE WHEN user_devices.user_id = EXCLUDED.user_id
                                  THEN user_devices.created_at ELSE EXCLUDED.created_at END,
                user_id = EXCLUDED.user_id,
                platform = EXCLUDED.platform,
                name = EXCLUDED.name,
                last_active_at = EXCLUDED.last_active_at
            """, nativeQuery = true)
    int upsert(@Param("userId") long userId, @Param("token") String token, @Param("platform") String platform,
               @Param("name") String name, @Param("now") OffsetDateTime now);

    /** 마지막 사용 최근 순으로 max대만 남김 */
    @Modifying
    @Query(value = """
            DELETE FROM user_devices
             WHERE user_id = :userId
               AND id NOT IN (SELECT id FROM user_devices WHERE user_id = :userId
                               ORDER BY last_active_at DESC, id DESC LIMIT :max)
            """, nativeQuery = true)
    int keepLatest(@Param("userId") long userId, @Param("max") int max);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update UserDeviceJpaEntity d set d.pushEnabled = :pushEnabled where d.id = :id and d.userId = :userId")
    int updatePushEnabled(@Param("userId") long userId, @Param("id") long id, @Param("pushEnabled") boolean pushEnabled);

    @Modifying
    @Query("delete from UserDeviceJpaEntity d where d.id = :id and d.userId = :userId")
    int deleteMine(@Param("userId") long userId, @Param("id") long id);

    /**
     * FCM이 무효라고 한 기기 지우기. 푸시 발송은 트랜잭션 밖(별도 스레드)에서 부르므로 이 메서드가 트랜잭션을 엽니다.
     */
    @Transactional
    @Modifying
    @Query("delete from UserDeviceJpaEntity d where d.id in :ids")
    int deleteByIds(@Param("ids") Collection<Long> ids);

    @Modifying
    @Query("delete from UserDeviceJpaEntity d where d.userId = :userId")
    int deleteAllOf(@Param("userId") long userId);

    @Modifying
    @Query("delete from UserDeviceJpaEntity d where d.lastActiveAt < :cutoff")
    int deleteInactiveBefore(@Param("cutoff") OffsetDateTime cutoff);
}
