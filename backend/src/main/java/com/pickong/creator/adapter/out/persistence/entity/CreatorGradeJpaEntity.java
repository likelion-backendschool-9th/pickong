package com.pickong.creator.adapter.out.persistence.entity;

import com.pickong.creator.domain.model.CreatorGrade;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "creator_grades")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CreatorGradeJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal feeRate;

    @Column(nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    public static CreatorGradeJpaEntity from(CreatorGrade grade) {
        CreatorGradeJpaEntity entity = new CreatorGradeJpaEntity();
        entity.id = grade.getId();
        entity.name = grade.getName();
        entity.feeRate = grade.getFeeRate();
        entity.createdAt = grade.getCreatedAt();
        return entity;
    }

    public CreatorGrade toDomain() {
        return CreatorGrade.restore(id, name, feeRate, createdAt);
    }

    public void changeFeeRate(BigDecimal feeRate) {
        this.feeRate = feeRate;
    }
}
