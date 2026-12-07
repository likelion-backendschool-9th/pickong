package com.pickong.creator.adapter.out.persistence.repository;

import com.pickong.creator.adapter.out.persistence.entity.PayoutAccountJpaEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayoutAccountJpaRepository extends JpaRepository<PayoutAccountJpaEntity, Long> {

    boolean existsByUserId(long userId);

    Optional<PayoutAccountJpaEntity> findByUserId(long userId);
}
