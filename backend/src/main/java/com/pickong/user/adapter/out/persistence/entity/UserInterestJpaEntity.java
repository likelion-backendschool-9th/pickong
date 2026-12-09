package com.pickong.user.adapter.out.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** user_interests 테이블 (V202612091000, #595). 회원이 고른 관심사 코드 한 줄 */
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Entity
@Table(name = "user_interests")
public class UserInterestJpaEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "code", nullable = false, length = 40)
    private String code;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    public static UserInterestJpaEntity of(Long userId, String code, OffsetDateTime createdAt) {
        UserInterestJpaEntity entity = new UserInterestJpaEntity();
        entity.userId = userId;
        entity.code = code;
        entity.createdAt = createdAt;
        return entity;
    }
}
