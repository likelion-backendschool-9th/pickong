package com.pickong.collection.application.port.in;

import com.pickong.collection.application.dto.AdminCollectionView.Detail;
import com.pickong.collection.application.dto.AdminCollectionView.Filter;
import com.pickong.collection.application.dto.AdminCollectionView.Page;
import java.util.UUID;

public interface AdminCollectionUseCase {
    Page list(long adminId, Filter filter, String query, int page);

    Detail detail(long adminId, UUID collectionId);
}
