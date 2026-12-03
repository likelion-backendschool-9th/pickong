package com.pickong.moderation.adapter.out.persistence.query;

import com.pickong.moderation.application.port.out.ReportEvidenceMediaPort;
import com.pickong.moderation.application.dto.ReportEvidenceKey;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 신고 증거 사진의 storage key (#362). report_media(moderation)와 media_files(media)를 읽기만 합니다.
 * 서명 주소는 서비스가 media의 MediaDownloadUseCase로 만듭니다.
 */
@Component
public class ReportEvidenceMediaAdapter implements ReportEvidenceMediaPort {

    private final JdbcTemplate jdbc;

    public ReportEvidenceMediaAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Map<Long, List<ReportEvidenceKey>> findStorageKeys(Collection<Long> reportIds) {
        if (reportIds == null || reportIds.isEmpty()) {
            return Map.of();
        }
        // pk_report_media(report_id, media_file_id)로 신고별로 읽고, 확인 끝난 사진만 스냅샷 순서대로
        String sql = """
                SELECT rm.report_id, mf.storage_key, rm.sort_order
                  FROM report_media rm
                  JOIN media_files mf ON mf.id = rm.media_file_id
                 WHERE rm.report_id IN (%s)
                   AND mf.status IN ('UPLOADED', 'PROCESSED')
                   AND mf.storage_key IS NOT NULL
                 ORDER BY rm.report_id, rm.sort_order
                """.formatted(SqlIn.placeholders(reportIds.size()));
        Map<Long, List<ReportEvidenceKey>> found = new LinkedHashMap<>();
        jdbc.query(sql, rs -> {
            found.computeIfAbsent(rs.getLong("report_id"), id -> new ArrayList<>()).add(
                    new ReportEvidenceKey(rs.getString("storage_key"), rs.getInt("sort_order")));
        }, reportIds.toArray());
        return found;
    }
}
