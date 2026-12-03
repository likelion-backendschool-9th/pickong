package com.pickong.social.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.social.application.dto.FollowUser;
import com.pickong.social.application.port.in.FollowListQueryUseCase;
import com.pickong.social.application.port.out.FollowListQueryPort;
import com.pickong.social.application.port.out.RelationRepository;
import com.pickong.social.domain.SocialErrorCode;
import com.pickong.user.application.dto.UserSummary;
import com.pickong.user.application.port.in.UserQueryUseCase;
import java.util.List;
import java.util.function.BiFunction;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 팔로워 · 팔로잉 목록 (#358). 공개 기준은 프로필 조회(UserProfileService.getProfile)와 같습니다. */
@Service
@Transactional(readOnly = true)
public class FollowListQueryService implements FollowListQueryUseCase {

    private final UserQueryUseCase userQueryUseCase;
    private final RelationRepository relationRepository;
    private final FollowListQueryPort followListQueryPort;

    public FollowListQueryService(UserQueryUseCase userQueryUseCase, RelationRepository relationRepository,
            FollowListQueryPort followListQueryPort) {
        this.userQueryUseCase = userQueryUseCase;
        this.relationRepository = relationRepository;
        this.followListQueryPort = followListQueryPort;
    }

    @Override
    public List<FollowUser> followersOf(long viewerId, String username) {
        return listOf(viewerId, username, followListQueryPort::findFollowers);
    }

    @Override
    public List<FollowUser> followingOf(long viewerId, String username) {
        return listOf(viewerId, username, followListQueryPort::findFollowing);
    }

    private List<FollowUser> listOf(long viewerId, String username, BiFunction<Long, Long, List<FollowUser>> query) {
        // 없거나 정상(ACTIVE)이 아니면 404 USER_NOT_FOUND (프로필과 같음)
        UserSummary target = userQueryUseCase.getActiveByUsername(username);
        if (target.id() != viewerId) {
            // 프로필과 같은 차단 기준: 1. 내가 차단했으면 목록 대신 빈 목록(화면은 [차단 해제]를 보여 줌)
            //   2. 상대만 나를 차단했으면 없는 회원처럼 404 (차단당한 사실이 드러나지 않게)
            if (relationRepository.existsBlock(viewerId, target.id())) {
                return List.of();
            }
            if (relationRepository.existsBlock(target.id(), viewerId)) {
                throw new BusinessException(SocialErrorCode.USER_NOT_FOUND);
            }
        }
        return query.apply(target.id(), viewerId);
    }
}
