package com.pickong.social.adapter.out.persistence.repository;

import com.pickong.social.adapter.out.persistence.entity.UserBlockJpaEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserBlockJpaRepository extends JpaRepository<UserBlockJpaEntity, Long> {

    /**
     * 차단 행을 넣음. 이미 있으면 아무것도 안 하고 0을 돌려줌
     * 먼저 확인하고 넣으면 동시에 온 두 요청이 둘 다 확인을 통과할 수 있어, UNIQUE 제약에 맡기고 넣은 행 수로 판정함
     */
    @Modifying
    @Query(value = """
            INSERT INTO user_blocks (blocker_id, blocked_id)
            VALUES (:blockerId, :blockedId)
            ON CONFLICT ON CONSTRAINT uk_user_blocks_blocker_blocked DO NOTHING
            """, nativeQuery = true)
    int insertIfAbsent(@Param("blockerId") Long blockerId, @Param("blockedId") Long blockedId);

    int deleteByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    boolean existsByBlockerIdAndBlockedId(Long blockerId, Long blockedId);

    /** 둘 중 누구든 상대를 차단했는지 (차단 효과는 양방향) */
    @Query("""
            SELECT COUNT(b) > 0 FROM UserBlockJpaEntity b
            WHERE (b.blockerId = :a AND b.blockedId = :b) OR (b.blockerId = :b AND b.blockedId = :a)
            """)
    boolean existsEitherWay(@Param("a") Long a, @Param("b") Long b);

    /** userId가 차단했거나 userId를 차단한 회원 id (상대 쪽 id만, 중복 없이) */
    @Query("""
            SELECT DISTINCT CASE WHEN b.blockerId = :userId THEN b.blockedId ELSE b.blockerId END
            FROM UserBlockJpaEntity b
            WHERE b.blockerId = :userId OR b.blockedId = :userId
            """)
    List<Long> findBlockedUserIdsEitherWay(@Param("userId") Long userId);
}
