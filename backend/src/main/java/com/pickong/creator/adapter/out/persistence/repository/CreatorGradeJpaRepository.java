package com.pickong.creator.adapter.out.persistence.repository;

import com.pickong.creator.adapter.out.persistence.entity.CreatorGradeJpaEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreatorGradeJpaRepository extends JpaRepository<CreatorGradeJpaEntity, Long> {
    List<CreatorGradeJpaEntity> findAllByOrderByIdAsc();
}
