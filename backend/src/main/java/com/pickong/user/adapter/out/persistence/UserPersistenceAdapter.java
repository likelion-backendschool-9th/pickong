package com.pickong.user.adapter.out.persistence;

import com.pickong.common.error.BusinessException;
import com.pickong.user.adapter.out.persistence.entity.UserJpaEntity;
import com.pickong.user.adapter.out.persistence.repository.UserJpaRepository;
import com.pickong.user.application.port.out.UserPersistencePort;
import com.pickong.user.domain.UserErrorCode;
import com.pickong.user.domain.model.User;
import com.pickong.user.domain.vo.UserStatus;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 회원 저장소. JPA 엔티티는 이 어댑터 밖으로 내보내지 않고 domain 모델로 바꿔서 돌려줍니다. */
@Component
public class UserPersistenceAdapter implements UserPersistencePort {

    /** V1 마이그레이션의 UNIQUE 인덱스 이름. 위반되면 어느 값이 겹쳤는지 이 이름으로 구분합니다. */
    private static final String USERNAME_UNIQUE = "uk_users_username_lower";
    private static final String EMAIL_UNIQUE = "uk_users_email_lower";

    private final UserJpaRepository userJpaRepository;

    @PersistenceContext
    private EntityManager entityManager;

    public UserPersistenceAdapter(UserJpaRepository userJpaRepository) {
        this.userJpaRepository = userJpaRepository;
    }

    @Override
    public Optional<User> findById(Long userId) {
        return userJpaRepository.findById(userId).map(UserJpaEntity::toDomain);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<User> findByIdForUpdate(Long userId) {
        return userJpaRepository.findByIdForUpdate(userId).map(entity -> {
            // 같은 트랜잭션에서 이미 읽은 엔티티도 잠금 획득 뒤의 최신 값으로 판단합니다.
            entityManager.refresh(entity);
            return entity.toDomain();
        });
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean updateStatusIfUnchanged(User previous, User updated) {
        if (previous.getId() == null || !previous.getId().equals(updated.getId())
                || !isAccountStatus(previous.getStatus()) || !isAccountStatus(updated.getStatus())
                || previous.getDeletedAt() != null || updated.getDeletedAt() != null) {
            throw new IllegalArgumentException("동일한 미탈퇴 회원의 제재 상태 변경만 저장할 수 있습니다.");
        }
        return userJpaRepository.updateStatusIfUnchanged(previous.getId(), previous.getStatus().name(),
                previous.getSuspendedUntil(), updated.getStatus().name(), updated.getSuspendedUntil(), updated.getUpdatedAt()) == 1;
    }

    private static boolean isAccountStatus(UserStatus status) {
        return status == UserStatus.ACTIVE || status == UserStatus.SUSPENDED || status == UserStatus.BANNED;
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return userJpaRepository.findByUsernameIgnoreCase(username).map(UserJpaEntity::toDomain);
    }

    @Override
    public boolean existsByUsername(String username) {
        return userJpaRepository.existsByUsernameIgnoreCase(username);
    }

    @Override
    public boolean existsByEmail(String email) {
        return userJpaRepository.existsByEmailIgnoreCase(email);
    }

    /**
     * saveAndFlush로 INSERT를 바로 실행해, UNIQUE 위반이 커밋 때가 아니라 여기서 나게 합니다.
     * 그래야 어떤 값이 겹쳤는지 알맞은 오류 코드로 바꿔 사용자에게 알려 줄 수 있습니다.
     */
    @Override
    public User save(User user) {
        try {
            return userJpaRepository.saveAndFlush(UserJpaEntity.from(user)).toDomain();
        } catch (DataIntegrityViolationException e) {
            throw translate(e);
        }
    }

    /** UPDATE 문을 바로 실행하므로 아이디 UNIQUE 위반도 여기서 납니다. */
    @Override
    @Transactional
    public void updateProfile(User user) {
        try {
            userJpaRepository.updateProfile(user.getId(), user.getUsername(), user.getDisplayName(), user.getBio(),
                    user.getRegion(), user.getUsernameChangedAt(), user.getUpdatedAt());
        } catch (DataIntegrityViolationException e) {
            throw translate(e);
        }
    }

    @Override
    @Transactional
    public void updateProfileImage(User user) {
        userJpaRepository.updateProfileImage(user.getId(), user.getProfileImageUrl(), user.getUpdatedAt());
    }

    @Override
    @Transactional
    public void updateWithdrawal(User user) {
        userJpaRepository.updateWithdrawal(user.getId(), user.getStatus().name(), user.getWithdrawalRequestedAt(), user.getUpdatedAt());
    }

    /** 익명화 아이디(deleted_{id})는 예약어라 다른 회원과 겹치지 않지만, 혹시 겹치면 UNIQUE가 막고 익명화가 되돌아갑니다(다음 실행에서 다시). */
    @Override
    @Transactional
    public void updateAnonymized(User user) {
        userJpaRepository.updateAnonymized(user.getId(), user.getUsername(), user.getStatus().name(), user.getDeletedAt(),
                user.getUpdatedAt());
    }

    @Override
    public List<Long> findWithdrawalIdsRequestedBefore(OffsetDateTime threshold, long afterId, int limit) {
        return userJpaRepository.findWithdrawalIdsRequestedBefore(threshold, afterId,
                PageRequest.of(0, limit));
    }

    /** UNIQUE 위반을 어느 값이 겹쳤는지에 따라 오류 코드로 바꿉니다. 모르는 위반은 그대로 둡니다(500). */
    private static RuntimeException translate(DataIntegrityViolationException e) {
        String message = String.valueOf(e.getMostSpecificCause().getMessage());
        if (message.contains(USERNAME_UNIQUE)) {
            return new BusinessException(UserErrorCode.USERNAME_TAKEN);
        }
        if (message.contains(EMAIL_UNIQUE)) {
            return new BusinessException(UserErrorCode.EMAIL_ALREADY_REGISTERED);
        }
        return e;
    }
}
