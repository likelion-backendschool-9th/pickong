package com.pickong.savedplace.adapter.out.persistence.repository;

import com.pickong.savedplace.adapter.out.persistence.entity.SavedPlaceJpaEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SavedPlaceJpaRepository extends JpaRepository<SavedPlaceJpaEntity, Long> {

    List<SavedPlaceJpaEntity> findByUserIdAndIdIn(Long userId, Collection<Long> ids);

    List<SavedPlaceJpaEntity> findByUserIdAndPlaceIdIn(Long userId, Collection<Long> placeIds);

    /** 여러 행을 잠글 때 순서가 같도록 id 순으로 잠급니다 (교착 방지). */
    @Query(value = "SELECT id FROM saved_places WHERE user_id = :userId AND id IN (:ids) ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Long> lockMine(@Param("userId") Long userId, @Param("ids") Collection<Long> ids);

    /** 탈퇴 정리용: 회원의 저장 장소를 모두 id 순으로 잠급니다({@link #lockMine}와 같은 순서). */
    @Query(value = "SELECT id FROM saved_places WHERE user_id = :userId ORDER BY id FOR UPDATE", nativeQuery = true)
    List<Long> lockAllMine(@Param("userId") Long userId);

    /** 컬렉션 담기용 공유 잠금. 삭제({@link #lockMine})와 같은 id 순서로 잠급니다. */
    @Query(value = "SELECT id FROM saved_places WHERE user_id = :userId AND id IN (:ids) ORDER BY id FOR SHARE", nativeQuery = true)
    List<Long> lockMineForShare(@Param("userId") Long userId, @Param("ids") Collection<Long> ids);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM SavedPlaceJpaEntity s WHERE s.userId = :userId AND s.id IN :ids")
    int deleteMine(@Param("userId") Long userId, @Param("ids") Collection<Long> ids);
}
