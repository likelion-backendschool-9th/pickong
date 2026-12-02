package com.pickong.savedplace.adapter.out.persistence.repository;

import com.pickong.savedplace.adapter.out.persistence.entity.SavedPlacePhotoJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SavedPlacePhotoJpaRepository extends JpaRepository<SavedPlacePhotoJpaEntity, Long> {

    long countBySavedPlaceId(Long savedPlaceId);

    boolean existsByMediaId(Long mediaId);
}
