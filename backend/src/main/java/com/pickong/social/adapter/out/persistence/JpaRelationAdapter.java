package com.pickong.social.adapter.out.persistence;

import com.pickong.social.adapter.out.persistence.entity.FollowJpaEntity;
import com.pickong.social.adapter.out.persistence.repository.FollowJpaRepository;
import com.pickong.social.adapter.out.persistence.repository.UserBlockJpaRepository;
import com.pickong.social.application.port.out.RelationRepository;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public class JpaRelationAdapter implements RelationRepository {

    private final FollowJpaRepository followJpaRepository;
    private final UserBlockJpaRepository userBlockJpaRepository;

    public JpaRelationAdapter(FollowJpaRepository followJpaRepository, UserBlockJpaRepository userBlockJpaRepository) {
        this.followJpaRepository = followJpaRepository;
        this.userBlockJpaRepository = userBlockJpaRepository;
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
}
