package com.pickong.collection.application.service;

import com.pickong.collection.application.dto.CollectionSearchItem;
import com.pickong.collection.application.port.in.CollectionSearchUseCase;
import com.pickong.collection.application.port.out.CollectionSearchPort;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 컬렉션 검색 (#368). 검색어 정규화(자모 분해 · 소문자 · 공백 제거)는 SQL 함수가 합니다. */
@Service
@Transactional(readOnly = true)
public class CollectionSearchService implements CollectionSearchUseCase {

    private final CollectionSearchPort collections;

    public CollectionSearchService(CollectionSearchPort collections) {
        this.collections = collections;
    }

    @Override
    public List<CollectionSearchItem> search(long viewerId, String query) {
        String q = query == null ? "" : query.strip();
        if (q.isEmpty()) {
            return List.of();
        }
        return collections.search(viewerId, q, MAX_RESULTS);
    }
}
