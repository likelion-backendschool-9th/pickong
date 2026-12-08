package com.pickong.collection.application.port.out;

import com.pickong.collection.application.dto.AdminCollectionView;
import com.pickong.collection.application.dto.AdminCollectionView.Action;
import com.pickong.collection.application.dto.AdminCollectionView.Detail;
import com.pickong.collection.application.dto.AdminCollectionView.Filter;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdminCollectionPort {
    List<AdminCollectionView> list(Filter filter, String query, int limit, int offset);

    Optional<Detail> detail(UUID collectionId, boolean includeSales);

    Optional<State> lock(UUID collectionId);

    void change(long collectionId, Action action, OffsetDateTime at);

    record State(long id, boolean hidden, boolean paid, boolean saleBlocked) {}
}
