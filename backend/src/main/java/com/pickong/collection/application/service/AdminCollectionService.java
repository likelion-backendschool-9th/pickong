package com.pickong.collection.application.service;

import com.pickong.admin.application.dto.AdminActionLogEntry;
import com.pickong.admin.application.port.in.AdminActionLogUseCase;
import com.pickong.admin.application.port.in.AdminFinancialAccessUseCase;
import com.pickong.admin.application.port.in.AdminModerationAccessUseCase;
import com.pickong.collection.application.dto.AdminCollectionView.Action;
import com.pickong.collection.application.dto.AdminCollectionView.Detail;
import com.pickong.collection.application.dto.AdminCollectionView.Filter;
import com.pickong.collection.application.dto.AdminCollectionView.Page;
import com.pickong.collection.application.port.in.AdminCollectionUseCase;
import com.pickong.collection.application.port.out.AdminCollectionPort;
import com.pickong.collection.domain.CollectionErrorCode;
import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import java.time.Clock;
import java.time.OffsetDateTime;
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
    private final AdminModerationAccessUseCase moderation;
    private final AdminActionLogUseCase audit;
    private final Clock clock;

    public AdminCollectionService(AdminCollectionPort collections, AdminFinancialAccessUseCase admins,
            AdminModerationAccessUseCase moderation, AdminActionLogUseCase audit, Clock clock) {
        this.collections = collections;
        this.admins = admins;
        this.moderation = moderation;
        this.audit = audit;
        this.clock = clock;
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

    @Override
    @Transactional
    public void change(long adminId, UUID collectionId, Action action, String reason) {
        requireActive(adminId);
        String note = reason == null ? "" : reason.strip();
        if (action == null || note.indexOf(0) >= 0 || note.codePointCount(0, note.length()) > 200
                || note.codePoints().allMatch(cp -> Character.isWhitespace(cp) || Character.isSpaceChar(cp))) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }

        var state = collections.lock(collectionId)
                .orElseThrow(() -> new BusinessException(CollectionErrorCode.COLLECTION_NOT_FOUND));
        boolean allowed = switch (action) {
            case HIDE, RESTORE -> moderation.lockContentModerationAccess(adminId);
            case BLOCK_SALE, UNBLOCK_SALE -> moderation.lockCollectionSaleAccess(adminId);
        };
        if (!allowed) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        boolean valid = switch (action) {
            case HIDE -> !state.hidden();
            case RESTORE -> state.hidden();
            case BLOCK_SALE -> state.paid() && !state.saleBlocked();
            case UNBLOCK_SALE -> state.saleBlocked();
        };
        if (!valid) {
            throw new BusinessException(CollectionErrorCode.COLLECTION_MODERATION_CONFLICT);
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        collections.change(state.id(), action, now);
        audit.record(new AdminActionLogEntry(adminId, switch (action) {
            case HIDE -> "HIDE_CONTENT";
            case RESTORE -> "RESTORE_CONTENT";
            case BLOCK_SALE -> "BLOCK_COLLECTION_SALE";
            case UNBLOCK_SALE -> "UNBLOCK_COLLECTION_SALE";
        }, "COLLECTION", state.id(), note, null, null, now));
    }

    private void requireActive(long adminId) {
        if (!admins.isActive(adminId)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }
}
