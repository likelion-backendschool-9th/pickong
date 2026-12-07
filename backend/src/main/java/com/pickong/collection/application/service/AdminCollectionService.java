package com.pickong.collection.application.service;

import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.collection.application.dto.AdminCollectionView.Detail;
import com.pickong.collection.application.dto.AdminCollectionView.Filter;
import com.pickong.collection.application.dto.AdminCollectionView.Page;
import com.pickong.collection.application.port.in.AdminCollectionUseCase;
import com.pickong.collection.application.port.out.AdminCollectionPort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdminCollectionService implements AdminCollectionUseCase {
    private static final int PAGE_SIZE = 20;

    private final AdminCollectionPort collections;
    private final AdminFinancialAccessUseCase admins;

    public AdminCollectionService(AdminCollectionPort collections, AdminFinancialAccessUseCase admins) {
        this.collections = collections;
        this.admins = admins;
    }

    @Override
    @Transactional(readOnly = true)
    public Page list(long adminId, Filter filter, String query, int page) {
        requireActive(adminId);
        String search = query == null ? "" : query.strip();
        if (page < 0 || page > 10_000 || search.length() > 100 || search.indexOf(0) >= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        var rows = collections.list(filter, search, PAGE_SIZE + 1, page * PAGE_SIZE);
        return new Page(List.copyOf(rows.subList(0, Math.min(PAGE_SIZE, rows.size()))), rows.size() > PAGE_SIZE);
    }

    @Override
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Detail detail(long adminId, UUID collectionId) {
        requireActive(adminId);
        return collections.detail(collectionId, admins.isActiveSuperAdmin(adminId))
                .orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
    }

    private void requireActive(long adminId) {
        if (!admins.isActive(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }
}
