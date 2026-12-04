package com.pickong.social.application.service;

import com.pickong.common.domain.ViewerRelation;
import com.pickong.common.error.BusinessException;
import com.pickong.social.application.dto.BlockedUser;
import com.pickong.social.application.dto.BlockedUserPage;
import com.pickong.social.application.port.in.RelationCommandUseCase;
import com.pickong.social.application.port.in.RelationQueryUseCase;
import com.pickong.social.application.port.out.BlockListQueryPort;
import com.pickong.social.application.port.out.RelationRepository;
import com.pickong.social.domain.SocialErrorCode;
import com.pickong.social.domain.event.UserFollowedEvent;
import com.pickong.user.application.port.in.UserCounterUseCase;
import com.pickong.user.application.port.out.UserPersistencePort;
import com.pickong.user.domain.model.User;
import com.pickong.user.domain.vo.UserStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

@Service
public class RelationCommandService implements RelationCommandUseCase, RelationQueryUseCase {

    private final RelationRepository relationRepository;
    private final UserPersistencePort userPersistencePort;
    private final UserCounterUseCase userCounterUseCase;
    private final BlockListQueryPort blockListQueryPort;
    private final ApplicationEventPublisher events;

    public RelationCommandService(RelationRepository relationRepository,
                                   UserPersistencePort userPersistencePort,
                                   UserCounterUseCase userCounterUseCase,
                                   BlockListQueryPort blockListQueryPort,
                                   ApplicationEventPublisher events) {
        this.relationRepository = relationRepository;
        this.userPersistencePort = userPersistencePort;
        this.userCounterUseCase = userCounterUseCase;
        this.blockListQueryPort = blockListQueryPort;
        this.events = events;
    }

    @Override
    @Transactional
    public void follow(Long followerId, String targetUsername) {
        User target = userPersistencePort.findByUsername(targetUsername)
                // 탈퇴 유예, 탈퇴 회원은 없는 회원처럼 404: 익명화 때 지운 팔로우가 다시 생기지 않게 (#103)
                .filter(user -> user.getStatus() != UserStatus.WITHDRAWN_PENDING && user.getStatus() != UserStatus.WITHDRAWN)
                .orElseThrow(() -> new BusinessException(SocialErrorCode.USER_NOT_FOUND));

        if (followerId.equals(target.getId())) {
            throw new BusinessException(SocialErrorCode.CANNOT_FOLLOW_SELF);
        }

        // 두 사람 사이 관계 변경은 한 번에 하나씩: 차단이 동시에 와도 아래 확인과 저장 사이에 끼어들지 못함
        relationRepository.lockPair(followerId, target.getId());

        // 차단한 사이는 팔로우 불가. 내가 차단했으면 해제 안내(409), 상대가 나를 차단했으면 없는 회원처럼(404)
        if (relationRepository.existsBlock(followerId, target.getId())) {
            throw new BusinessException(SocialErrorCode.CANNOT_FOLLOW_BLOCKED);
        }
        if (relationRepository.existsBlock(target.getId(), followerId)) {
            throw new BusinessException(SocialErrorCode.USER_NOT_FOUND);
        }

        if (relationRepository.existsFollow(followerId, target.getId())) {
            throw new BusinessException(SocialErrorCode.ALREADY_FOLLOWING);
        }

        relationRepository.saveFollow(followerId, target.getId());
        userCounterUseCase.incrementFollowingCount(followerId);
        userCounterUseCase.incrementFollowerCount(target.getId());
        events.publishEvent(new UserFollowedEvent(followerId, target.getId()));
    }

    @Override
    @Transactional
    public void unfollow(Long followerId, String targetUsername) {
        User target = userPersistencePort.findByUsername(targetUsername)
                .orElseThrow(() -> new BusinessException(SocialErrorCode.USER_NOT_FOUND));

        relationRepository.lockPair(followerId, target.getId());
        boolean deleted = relationRepository.deleteFollow(followerId, target.getId());
        if (!deleted) {
            throw new BusinessException(SocialErrorCode.FOLLOW_NOT_FOUND);
        }

        userCounterUseCase.decrementFollowingCount(followerId);
        userCounterUseCase.decrementFollowerCount(target.getId());
    }

    @Override
    public List<Long> getFollowingIds(Long userId) {
        return relationRepository.findFollowingIds(userId);
    }

    @Override
    @Transactional(readOnly = true)
    public ViewerRelation relationOf(Long viewerId, Long ownerId) {
        if (viewerId == null) {
            return ViewerRelation.ANONYMOUS;
        }
        if (viewerId.equals(ownerId)) {
            return ViewerRelation.OWNER;
        }
        if (relationRepository.existsBlockEitherWay(viewerId, ownerId)) {
            return ViewerRelation.BLOCKED;
        }
        return relationRepository.existsFollow(viewerId, ownerId) ? ViewerRelation.FOLLOWER : ViewerRelation.OTHER;
    }

    /**
     * 1. 대상 회원 찾기(없으면 404) → 2. 자기 자신이면 400 → 3. 두 사람 쌍 잠금 → 4. 차단 저장(이미 있으면 409)
     * → 5. 서로의 팔로우를 끊고, 끊은 관계마다 팔로워 · 팔로잉 수를 줄임
     * 4 · 5가 한 트랜잭션이라 팔로우만 끊기고 차단이 안 되는 일은 없음
     * 3번 잠금이 없으면 동시에 온 팔로우가 "차단 없음"을 본 뒤 5번이 끝나고 팔로우를 저장해 차단 · 팔로우가 함께 남을 수 있음
     */
    @Override
    @Transactional
    public void block(Long blockerId, String targetUsername) {
        User target = userPersistencePort.findByUsername(targetUsername)
                .orElseThrow(() -> new BusinessException(SocialErrorCode.USER_NOT_FOUND));
        Long targetId = target.getId();
        if (blockerId.equals(targetId)) {
            throw new BusinessException(SocialErrorCode.CANNOT_BLOCK_SELF);
        }
        relationRepository.lockPair(blockerId, targetId);
        if (!relationRepository.saveBlock(blockerId, targetId)) {
            throw new BusinessException(SocialErrorCode.ALREADY_BLOCKED);
        }
        unfollowQuietly(blockerId, targetId);
        unfollowQuietly(targetId, blockerId);
    }

    /** 1. 대상 회원 찾기(없으면 404) → 2. 차단 지우기(없으면 404). 끊었던 팔로우는 되살리지 않음 */
    @Override
    @Transactional
    public void unblock(Long blockerId, String targetUsername) {
        User target = userPersistencePort.findByUsername(targetUsername)
                .orElseThrow(() -> new BusinessException(SocialErrorCode.USER_NOT_FOUND));
        relationRepository.lockPair(blockerId, target.getId());
        if (!relationRepository.deleteBlock(blockerId, target.getId())) {
            throw new BusinessException(SocialErrorCode.BLOCK_NOT_FOUND);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isBlockedEitherWay(Long userA, Long userB) {
        if (userA == null || userB == null) {
            return false;
        }
        return relationRepository.existsBlockEitherWay(userA, userB);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasBlocked(Long blockerId, Long blockedId) {
        if (blockerId == null || blockedId == null) {
            return false;
        }
        return relationRepository.existsBlock(blockerId, blockedId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> blockedUserIds(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return relationRepository.findBlockedUserIdsEitherWay(userId);
    }

    /** limit보다 1개 더 읽어 다음 페이지가 있는지 판단함 (게시물 목록과 같은 방식) */
    @Override
    @Transactional(readOnly = true)
    public BlockedUserPage myBlocks(Long userId, Long cursor, int limit) {
        List<BlockedUser> rows = blockListQueryPort.findBlockedUsers(userId, cursor, limit + 1);
        boolean hasNext = rows.size() > limit;
        List<BlockedUser> users = hasNext ? rows.subList(0, limit) : rows;
        Long nextCursor = hasNext ? users.get(users.size() - 1).blockId() : null;
        return new BlockedUserPage(List.copyOf(users), nextCursor, hasNext);
    }

    /**
     * 1. 팔로우로 이어진 상대 모으기 → 2. 상대마다 쌍 잠금을 먼저 모두 잡음 → 3. 양방향 팔로우를 끊고 수를 줄임
     * 잠금을 먼저 다 잡는 것은 교착 가능성을 줄이기 위함. 다만 익명화(anonymize)가 이 회원 행을 이미 FOR UPDATE로 잠근 상태라,
     * 같은 때 상대가 언팔로우, 차단하면 교착이 될 수 있음. 익명화 쪽이 실패해도 다음 날 예약 작업이 다시 처리함
     */
    @Override
    @Transactional
    public void removeAllFollowsOf(Long userId) {
        Set<Long> others = new TreeSet<>(relationRepository.findFollowingIds(userId));
        others.addAll(relationRepository.findFollowerIds(userId));
        others.forEach(other -> relationRepository.lockPair(userId, other));
        others.forEach(other -> {
            unfollowQuietly(userId, other);
            unfollowQuietly(other, userId);
        });
    }

    // 팔로우가 있을 때만 끊고 수를 줄임 (없는 관계의 수를 줄이지 않게)
    private void unfollowQuietly(Long followerId, Long followeeId) {
        if (relationRepository.deleteFollow(followerId, followeeId)) {
            userCounterUseCase.decrementFollowingCount(followerId);
            userCounterUseCase.decrementFollowerCount(followeeId);
        }
    }
}
