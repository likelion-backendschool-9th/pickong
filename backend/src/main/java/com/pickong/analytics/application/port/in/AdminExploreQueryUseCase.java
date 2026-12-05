package com.pickong.analytics.application.port.in;

import com.pickong.analytics.application.dto.AdminExplore;
import java.util.List;

public interface AdminExploreQueryUseCase {

    List<AdminExplore.Region> regions();

    List<AdminExplore.Shape> regionShapes();

    /** 최신순 12건 */
    List<AdminExplore.Event> recentActivity();

    /** days는 7, 30, 90. 게시물, 댓글, 좋아요, 저장이 만들어진 시각 */
    AdminExplore.Heatmap heatmap(int days);
}
