package com.pickong.feed.adapter.out.persistence.repository;

import com.pickong.feed.adapter.out.persistence.entity.FeedSectionJpaEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 게시물의 장소 카드 (#308) */
public interface FeedSectionJpaRepository extends JpaRepository<FeedSectionJpaEntity, Long> {

    List<FeedSectionJpaEntity> findAllByFeedIdInOrderBySortOrder(Collection<Long> feedIds);

    void deleteAllByFeedId(Long feedId);
}
