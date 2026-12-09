package com.pickong.user.adapter.out.persistence;

import com.pickong.user.adapter.out.persistence.entity.UserInterestJpaEntity;
import com.pickong.user.adapter.out.persistence.repository.UserInterestJpaRepository;
import com.pickong.user.application.port.out.UserInterestPersistencePort;
import java.time.OffsetDateTime;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
public class UserInterestPersistenceAdapter implements UserInterestPersistencePort {

    private final UserInterestJpaRepository repository;

    public UserInterestPersistenceAdapter(UserInterestJpaRepository repository) {
        this.repository = repository;
    }

    @Override
    public Set<String> findCodes(Long userId) {
        return Set.copyOf(repository.findCodesByUserId(userId));
    }

    @Override
    public void replace(Long userId, Set<String> codes, OffsetDateTime now) {
        // 1. 회원 행 잠금 → 2. 기존 관심사 삭제 → 3. 새로 넣기
        repository.lockUser(userId);
        repository.deleteByUserId(userId);
        repository.saveAll(codes.stream().map(code -> UserInterestJpaEntity.of(userId, code, now)).toList());
    }

    @Override
    public void deleteAll(Long userId) {
        repository.deleteByUserId(userId);
    }
}
