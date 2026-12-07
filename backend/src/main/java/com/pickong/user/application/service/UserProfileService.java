package com.pickong.user.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.media.application.port.in.MediaAttachmentUseCase;
import com.pickong.user.application.dto.AdminMemberProfile;
import com.pickong.user.application.dto.MyProfile;
import com.pickong.user.application.dto.ProfileBlock;
import com.pickong.user.application.dto.UpdateProfileCommand;
import com.pickong.user.application.dto.UserProfile;
import com.pickong.user.application.dto.UserSummary;
import com.pickong.user.application.port.in.UserCommandUseCase;
import com.pickong.user.application.port.in.UserCounterUseCase;
import com.pickong.user.application.port.in.UserQueryUseCase;
import com.pickong.user.application.port.out.UserPersistencePort;
import com.pickong.user.application.port.out.UserQueryPort;
import com.pickong.user.adapter.out.persistence.repository.UserJpaRepository;
import com.pickong.user.domain.UserErrorCode;
import com.pickong.user.domain.model.User;
import com.pickong.user.domain.vo.UserStatus;
import com.pickong.user.domain.vo.Username;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 내 정보 조회 · 프로필 수정, 아이디 사용 가능 여부.
 * 글자 수 · 형식 · 14일 제한 같은 규칙은 domain(User · Username)에 있고, 이 서비스는 저장소가 필요한 확인(사용 중 · 예약어)과 순서만 맡습니다.
 */
@Service
@Transactional(readOnly = true)
public class UserProfileService implements UserQueryUseCase, UserCommandUseCase, UserCounterUseCase {

    private final UserPersistencePort userPersistencePort;
    private final UserJpaRepository userJpaRepository;
    // 프로필의 팔로우 여부 (follows를 조회 SQL로 읽음, #234)
    private final UserQueryPort userQueryPort;
    // 프로필 사진이 내가 올린 PROFILE_IMAGE인지 확인하고 공개 주소를 받음 (#459, 6.2 user → media)
    private final MediaAttachmentUseCase mediaAttachmentUseCase;
    private final Clock clock;

    public UserProfileService(UserPersistencePort userPersistencePort, UserJpaRepository userJpaRepository, Clock clock,
            UserQueryPort userQueryPort, MediaAttachmentUseCase mediaAttachmentUseCase) {
        this.userPersistencePort = userPersistencePort;
        this.userJpaRepository = userJpaRepository;
        this.clock = clock;
        this.userQueryPort = userQueryPort;
        this.mediaAttachmentUseCase = mediaAttachmentUseCase;
    }

    @Override
    public MyProfile getMe(Long userId) {
        return toMyProfile(load(userId), OffsetDateTime.now(clock));
    }

    /** 정상(ACTIVE) 회원만 보여 줍니다. 탈퇴 중인 회원의 프로필은 숨긴다는 탈퇴 정책을 따르고, 정지 · 영구 정지 회원도 같이 숨깁니다. */
    @Override
    public UserProfile getProfile(Long viewerId, String username) {
        User user = loadActive(username);
        boolean me = user.getId().equals(viewerId);
        // 차단 (#179): 1. 내가 차단했으면 상단만 보여 주고 프론트가 [차단 해제] 버튼을 띄움
        //   → 2. 상대만 나를 차단했으면 없는 회원처럼 404 (게시물 상세와 같은 기준, 차단당한 사실이 드러나지 않게)
        //   서로 차단한 경우는 1번: 404로 막으면 내 쪽 차단을 프로필에서 풀 수 없어서
        boolean blocked = false;
        if (viewerId != null && !me) {
            ProfileBlock block = userQueryPort.blockBetween(viewerId, user.getId());
            if (!block.blocking() && block.blockedBy()) {
                throw new BusinessException(UserErrorCode.USER_NOT_FOUND);
            }
            blocked = block.blocking();
        }
        // 팔로우 여부: 본인 · 비로그인 · 차단이면 false(차단하면 팔로우가 끊김), 아니면 follows를 매번 새로 읽음 (#234)
        boolean following = viewerId != null && !me && !blocked && userQueryPort.isFollowing(viewerId, user.getId());
        return new UserProfile(user.getPublicId(), user.getUsername(), user.getDisplayName(), user.getProfileImageUrl(),
                user.getBio(), user.getRegion(), user.getFeedCount(), user.getFollowerCount(), user.getFollowingCount(),
                me, following, blocked);
    }

    /** 프로필 조회(getProfile)와 같은 기준으로 정상(ACTIVE) 회원만 돌려줍니다. */
    @Override
    public UserSummary getActiveByUsername(String username) {
        User user = loadActive(username);
        return new UserSummary(user.getId(), user.getPublicId(), user.getUsername(), user.getDisplayName(),
                user.getProfileImageUrl());
    }

    @Override
    public AdminMemberProfile findForAdmin(long userId) {
        User user = userPersistencePort.findById(userId)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
        String displayName = user.getDisplayName();
        String nickname = displayName == null || displayName.isBlank() ? user.getUsername() : displayName;
        return new AdminMemberProfile(user.getId(), user.getUsername(), nickname, user.getProfileImageUrl(),
                user.getStatus().name(), user.getCreatedAt(), user.getFollowerCount(), user.getFollowingCount());
    }

    private User loadActive(String username) {
        return userPersistencePort.findByUsername(username)
                .filter(u -> u.getStatus() == UserStatus.ACTIVE)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND));
    }

    /** 형식이 틀리면 400, 예약어이거나 누가 쓰고 있으면 false */
    @Override
    public boolean isUsernameAvailable(String rawUsername) {
        Username username = Username.of(rawUsername);
        return !username.isReserved() && !userPersistencePort.existsByUsername(username.value());
    }

    @Override
    public Long findIdByUsername(String username) {
        return userPersistencePort.findByUsername(username)
                .orElseThrow(() -> new BusinessException(UserErrorCode.USER_NOT_FOUND))
                .getId();
    }

    /**
     * 보낸 항목만 순서대로 바꿉니다. 하나라도 규칙에 어긋나면 아무것도 저장하지 않습니다(전부 확인한 뒤 한 번에 저장).
     * <ol>
     *   <li>아이디: 형식 → 지금과 같으면 그대로 → 14일 제한(domain) → 예약어 · 사용 중</li>
     *   <li>이름 · 소개 · 활동 지역: null을 보내면 지움, 글자 수 제한(domain)</li>
     * </ol>
     * 동시에 같은 아이디로 바꾸는 경우는 DB UNIQUE가 막고 저장소가 USERNAME_TAKEN으로 바꿉니다.
     */
    @Override
    @Transactional
    public MyProfile updateProfile(Long userId, UpdateProfileCommand command) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        User user = load(userId);

        if (command.username() != null) {
            user = changeUsername(user, command.username(), now);
        }
        if (command.name() != null) {
            user = user.rename(command.name().orElse(null), now);
        }
        if (command.bio() != null) {
            user = user.changeBio(command.bio().orElse(null), now);
        }
        if (command.region() != null) {
            user = user.changeRegion(command.region().orElse(null), now);
        }

        userPersistencePort.updateProfile(user);
        return toMyProfile(user, now);
    }

    /**
     * 프로필 사진 바꾸기 · 빼기 (#459). 사진 확인은 media가 하고(사진 행을 이 트랜잭션 끝까지 잠금), 받은 공개 주소를 저장합니다.
     * 바꾸기 전 사진 파일은 지우지 않습니다(그룹 대표 사진과 같음, 정리 작업은 별도 이슈).
     */
    @Override
    @Transactional
    public MyProfile changeProfileImage(Long userId, Long mediaId) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        User user = load(userId);
        String url = mediaId == null ? null : mediaAttachmentUseCase.ensureAttachableToProfileImage(userId, mediaId);
        User changed = user.changeProfileImage(url, now);
        userPersistencePort.updateProfileImage(changed);
        return toMyProfile(changed, now);
    }

    /** 아이디 변경. 형식 확인(Username.of)과 14일 제한(User)은 domain이, 사용 중 확인은 여기서 합니다. */
    private User changeUsername(User user, Optional<String> requested, OffsetDateTime now) {
        Username username = Username.of(requested.orElseThrow(() -> new BusinessException(UserErrorCode.INVALID_USERNAME)));
        User changed = user.changeUsername(username, now);
        if (changed == user) {
            return user;
        }
        if (username.isReserved() || userPersistencePort.existsByUsername(username.value())) {
            throw new BusinessException(UserErrorCode.USERNAME_TAKEN);
        }
        return changed;
    }

    @Override
    @Transactional
    public void incrementFeedCount(Long userId) {
        userJpaRepository.incrementFeedCount(userId);
    }

    @Override
    @Transactional
    public void decrementFeedCount(Long userId) {
        userJpaRepository.decrementFeedCount(userId);
    }

    @Override
    @Transactional
    public void decrementFeedCountBy(Long userId, int count) {
        userJpaRepository.decrementFeedCountBy(userId, count);
    }

    @Override
    @Transactional
    public void incrementFollowerCount(Long userId) {
        userJpaRepository.incrementFollowerCount(userId);
    }

    @Override
    @Transactional
    public void decrementFollowerCount(Long userId) {
        userJpaRepository.decrementFollowerCount(userId);
    }

    @Override
    @Transactional
    public void incrementFollowingCount(Long userId) {
        userJpaRepository.incrementFollowingCount(userId);
    }

    @Override
    @Transactional
    public void decrementFollowingCount(Long userId) {
        userJpaRepository.decrementFollowingCount(userId);
    }

    private User load(Long userId) {
        return userPersistencePort.findById(userId)
                .orElseThrow(() -> new IllegalStateException("로그인한 회원의 행이 없습니다: " + userId));
    }

    /** 다음 아이디 변경 가능 시각은 이미 지났으면 null로 보냅니다. (화면은 null이면 '지금 바꿀 수 있음') */
    private static MyProfile toMyProfile(User user, OffsetDateTime now) {
        OffsetDateTime changeableAt = user.usernameChangeableAt();
        return new MyProfile(user.getPublicId(), user.getUsername(), user.getDisplayName(), user.getProfileImageUrl(),
                user.getBio(), user.getRegion(), user.getFeedCount(), user.getFollowerCount(), user.getFollowingCount(),
                changeableAt != null && now.isBefore(changeableAt) ? changeableAt : null);
    }
}
