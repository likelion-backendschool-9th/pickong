package com.pickong.creator.application.port.out;

import com.pickong.creator.application.dto.AdminCreatorApplicationView;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public interface AdminCreatorApplicationQueryPort {

    List<AdminCreatorApplicationView> findVisible(Set<CreatorApplicationStatus> statuses);

    Optional<AdminCreatorApplicationView> findReviewed(UUID applicationId);

    long countVisiblePending();
}
