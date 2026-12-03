package com.pickong.feed.application.service;

import com.pickong.common.error.BusinessException;
import com.pickong.feed.application.dto.FeedEvidence;
import com.pickong.feed.application.port.in.FeedEvidenceQueryUseCase;
import com.pickong.feed.application.port.out.FeedRepository;
import com.pickong.feed.domain.FeedErrorCode;
import com.pickong.feed.domain.model.Feed;
import com.pickong.feed.domain.model.FeedNote;
import com.pickong.feed.domain.model.FeedPhoto;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게시물의 지금 모습을 다른 모듈에 줌 (#362). 신고 접수가 스냅샷(글)과 사진 기록을 만들 때 부릅니다.
 * 없는 게시물을 예외 대신 빈 값으로 돌려줘, 부르는 모듈이 자기 오류 코드로 답할 수 있게 합니다.
 */
@Service
public class FeedEvidenceQueryService implements FeedEvidenceQueryUseCase {

    private final FeedRepository feedRepository;

    public FeedEvidenceQueryService(FeedRepository feedRepository) {
        this.feedRepository = feedRepository;
    }

    /** 1. 게시물 읽기 (없으면 빈 값) → 2. 삭제됐으면 빈 값 → 3. 사진과 텍스트를 보이는 순서로 합쳐 번호 매기기 */
    @Override
    @Transactional(readOnly = true)
    public Optional<FeedEvidence> evidenceOf(Long feedId) {
        Feed feed;
        try {
            feed = feedRepository.findById(feedId);
        } catch (BusinessException exception) {
            // 없는 게시물만 빈 값. 그 밖의 오류는 원인이 가려지지 않게 그대로 던짐 (FeedAccessQueryService와 같음)
            if (exception.getErrorCode() == FeedErrorCode.FEED_NOT_FOUND) {
                return Optional.empty();
            }
            throw exception;
        }
        if (feed.getDeletedAt() != null) {
            return Optional.empty();
        }
        return Optional.of(evidence(feed));
    }

    /** 게시물을 한 번에 읽어 신고마다 부르지 않게 함 (N+1 방지). 없거나 삭제된 게시물은 빼고 숨김은 그대로 */
    @Override
    @Transactional(readOnly = true)
    public Map<Long, FeedEvidence> evidenceOf(Collection<Long> feedIds) {
        if (feedIds == null || feedIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, FeedEvidence> found = new HashMap<>();
        for (Feed feed : feedRepository.findAllByIds(feedIds)) {
            if (feed.getDeletedAt() == null) {
                found.put(feed.getId(), evidence(feed));
            }
        }
        return found;
    }

    private static FeedEvidence evidence(Feed feed) {
        return new FeedEvidence(feed.getContent(), items(feed));
    }

    /** 사진과 텍스트는 sort_order 번호 하나를 나눠 씀 (#308) → 합쳐서 정렬한 뒤 1부터 번호를 매김 */
    static List<FeedEvidence.Item> items(Feed feed) {
        record Raw(int sortOrder, FeedEvidence.Kind kind, String text, Long mediaFileId) {
        }
        List<Raw> raw = new ArrayList<>();
        for (FeedPhoto photo : feed.getPhotos()) {
            raw.add(new Raw(photo.getSortOrder(), FeedEvidence.Kind.PHOTO, photo.getCaption(), photo.getMediaFileId()));
        }
        for (FeedNote note : feed.getNotes()) {
            raw.add(new Raw(note.getSortOrder(), FeedEvidence.Kind.NOTE, note.getContent(), null));
        }
        raw.sort(Comparator.comparingInt(Raw::sortOrder));
        List<FeedEvidence.Item> items = new ArrayList<>();
        for (int i = 0; i < raw.size(); i++) {
            Raw r = raw.get(i);
            items.add(new FeedEvidence.Item(r.kind(), i + 1, r.text(), r.mediaFileId()));
        }
        return items;
    }
}
