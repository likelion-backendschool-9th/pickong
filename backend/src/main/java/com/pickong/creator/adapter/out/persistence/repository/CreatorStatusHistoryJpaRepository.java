package com.pickong.creator.adapter.out.persistence.repository;

import com.pickong.creator.adapter.out.persistence.entity.CreatorStatusHistoryJpaEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreatorStatusHistoryJpaRepository extends JpaRepository<CreatorStatusHistoryJpaEntity, Long> {
    List<CreatorStatusHistoryJpaEntity> findAllByCreatorIdOrderByChangedAtDescIdDesc(long creatorId);
}
