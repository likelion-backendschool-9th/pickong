package com.pickong.social.adapter.out.persistence;

import com.pickong.social.adapter.out.persistence.entity.FollowJpaEntity;
import com.pickong.social.adapter.out.persistence.repository.FollowJpaRepository;
import com.pickong.social.adapter.out.persistence.repository.UserBlockJpaRepository;
import com.pickong.social.application.port.out.RelationRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public class JpaRelationAdapter implements RelationRepository {

    // 두 회원 쌍 잠금의 첫 번째 키. 다른 기능이 advisory lock을 쓰더라도 이 숫자로 구분됨
    private static final int RELATION_LOCK_SPACE = 179;

    private final FollowJpaRepository followJpaRepository;
    private final UserBlockJpaRepository userBlockJpaRepository;
    private final JdbcTemplate jdbc;

    public JpaRelationAdapter(FollowJpaRepository followJpaRepository, UserBlockJpaRepository userBlockJpaRepository,
            JdbcTemplate jdbc) {
        this.followJpaRepository = followJpaRepository;
        this.userBlockJpaRepository = userBlockJpaRepository;
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void saveFollow(Long followerId, Long followeeId) {
        followJpaRepository.save(FollowJpaEntity.of(followerId, followeeId));
    }

    @Override
    @Transactional
    public boolean deleteFollow(Long followerId, Long followeeId) {
        return followJpaRepository.deleteByFollowerIdAndFolloweeId(followerId, followeeId) > 0;
    }

    @Override
    public boolean existsFollow(Long followerId, Long followeeId) {
        return followJpaRepository.existsByFollowerIdAndFolloweeId(followerId, followeeId);
    }

    @Override
    public List<Long> findFollowingIds(Long followerId) {
        return followJpaRepository.findFolloweeIdsByFollowerId(followerId);
    }

    @Override
    public List<Long> findFollowerIds(Long followeeId) {
        return followJpaRepository.findFollowerIdsByFolloweeId(followeeId);
    }

    @Override
    @Transactional
    public boolean saveBlock(Long blockerId, Long blockedId) {
        return userBlockJpaRepository.insertIfAbsent(blockerId, blockedId) > 0;
    }

    @Override
    @Transactional
    public boolean deleteBlock(Long blockerId, Long blockedId) {
        return userBlockJpaRepository.deleteByBlockerIdAndBlockedId(blockerId, blockedId) > 0;
    }

    @Override
    public boolean existsBlock(Long blockerId, Long blockedId) {
        return userBlockJpaRepository.existsByBlockerIdAndBlockedId(blockerId, blockedId);
    }

    @Override
    public boolean existsBlockEitherWay(Long userA, Long userB) {
        return userBlockJpaRepository.existsEitherWay(userA, userB);
    }

    @Override
    public List<Long> findBlockedUserIdsEitherWay(Long userId) {
        return userBlockJpaRepository.findBlockedUserIdsEitherWay(userId);
    }

    /**
     * PostgreSQL 트랜잭션 잠금(pg_advisory_xact_lock)으로 두 회원 쌍을 잠금. 커밋 · 롤백 때 자동으로 풀림
     * 1. 작은 id → 큰 id 순서로 키를 만들어 (A, B)와 (B, A)가 같은 잠금이 됨 → 잠금이 하나뿐이라 교착이 없음
     * 2. 키는 int 두 개라 (작은 id, 큰 id)를 int 하나로 줄임. 다른 쌍과 우연히 같아도 잠깐 기다릴 뿐 결과는 같음
     * users 행을 FOR UPDATE로 잠그지 않는 이유: user 모듈 테이블을 social이 직접 잠그게 돼서 (blueprint 6.1)
     */
    @Override
    public void lockPair(Long userA, Long userB) {
        long low = Math.min(userA, userB);
        long high = Math.max(userA, userB);
        int key = Long.hashCode(low * 31 + high);
        jdbc.query("SELECT pg_advisory_xact_lock(?, ?)", rs -> null, RELATION_LOCK_SPACE, key);
    }
}
