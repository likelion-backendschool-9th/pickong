package com.pickong.creator.application.port.out;

import com.pickong.creator.application.dto.AdminCreatorApplicationView;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.util.List;
import java.util.Set;

public interface AdminCreatorApplicationQueryPort {

    List<AdminCreatorApplicationView> findVisible(Set<CreatorApplicationStatus> statuses);

    long countVisiblePending();
}
