package com.pickong.user.adapter.out.persistence.repository;

import com.pickong.user.adapter.out.persistence.entity.UserInterestJpaEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserInterestJpaRepository extends JpaRepository<UserInterestJpaEntity, Long> {

    @Query("SELECT i.code FROM UserInterestJpaEntity i WHERE i.userId = :userId")
    List<String> findCodesByUserId(@Param("userId") Long userId);

    /** 같은 회원의 관심사 수정을 한 줄로 세우려고 회원 행을 잠금 (트랜잭션이 끝날 때 풀림) */
    @Query(value = "SELECT id FROM users WHERE id = :userId FOR UPDATE", nativeQuery = true)
    List<Long> lockUser(@Param("userId") Long userId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM UserInterestJpaEntity i WHERE i.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
