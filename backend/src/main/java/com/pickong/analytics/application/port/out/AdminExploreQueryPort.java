package com.pickong.analytics.application.port.out;

import com.pickong.analytics.application.dto.AdminExplore;
import java.time.OffsetDateTime;
import java.util.List;

public interface AdminExploreQueryPort {

    List<AdminExplore.Region> regions();

    List<AdminExplore.Shape> regionShapes();

    List<AdminExplore.Event> recentActivity(int limit);

    List<AdminExplore.Cell> activityByHour(OffsetDateTime from);
}
