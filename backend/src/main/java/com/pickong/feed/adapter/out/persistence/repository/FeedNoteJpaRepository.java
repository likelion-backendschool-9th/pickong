package com.pickong.feed.adapter.out.persistence.repository;

import com.pickong.feed.adapter.out.persistence.entity.FeedNoteJpaEntity;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** 게시물 포스트잇 (#308) */
public interface FeedNoteJpaRepository extends JpaRepository<FeedNoteJpaEntity, Long> {
    List<FeedNoteJpaEntity> findAllByFeedIdInOrderBySortOrder(Collection<Long> feedIds);

    void deleteAllByFeedId(Long feedId);
}
