package com.pickong.terms.adapter.out.persistence.query;

import com.pickong.terms.application.port.out.AdminTermsQueryPort;
import com.pickong.terms.domain.vo.TermsType;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** 약관 현황. users는 탈퇴 여부만 읽음 */
@Repository
public class AdminTermsQueryAdapter implements AdminTermsQueryPort {

    // 철회한 동의와 탈퇴한 회원은 버전별 동의 수에서 뺌
    private static final String VERSIONS = """
            SELECT t.id, t.type, t.version, t.title, t.effective_at, t.is_required, t.requires_reconsent, t.content_url,
                   count(a.id) FILTER (WHERE a.revoked_at IS NULL AND u.status <> 'WITHDRAWN') AS agreed
              FROM terms t
              LEFT JOIN user_terms_agreements a ON a.terms_id = t.id
              LEFT JOIN users u ON u.id = a.user_id
             GROUP BY t.id
             ORDER BY t.effective_at, t.id
            """;

    // 기준은 이미 시행된 재동의 필요 버전 중 시행일이 가장 늦고, 같으면 id가 큰 것.
    // 그 시행일 이후 버전에 철회하지 않은 동의가 있으면 유효. 재동의 필요 버전이 없으면 모든 동의가 유효
    private static final String VALID = """
            WITH effective AS (
                SELECT id, type, effective_at, requires_reconsent
                  FROM terms
                 WHERE effective_at <= ?
            ),
            baseline AS (
                SELECT DISTINCT ON (type) type, effective_at AS baseline_at
                  FROM effective
                 WHERE requires_reconsent
                 ORDER BY type, effective_at DESC, id DESC
            )
            SELECT t.type, count(DISTINCT a.user_id) AS total
              FROM terms t
              JOIN user_terms_agreements a ON a.terms_id = t.id AND a.revoked_at IS NULL
              JOIN users u ON u.id = a.user_id AND u.status <> 'WITHDRAWN'
              LEFT JOIN baseline b ON b.type = t.type
             WHERE b.baseline_at IS NULL OR t.effective_at >= b.baseline_at
             GROUP BY t.type
            """;

    private final JdbcTemplate jdbc;

    public AdminTermsQueryAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public long members() {
        Long count = jdbc.queryForObject("SELECT count(*) FROM users WHERE status <> 'WITHDRAWN'", Long.class);
        return count == null ? 0 : count;
    }

    @Override
    public List<VersionCount> versions() {
        return jdbc.query(VERSIONS, (rs, row) -> new VersionCount(
                rs.getLong("id"),
                TermsType.valueOf(rs.getString("type")),
                rs.getString("version"),
                rs.getString("title"),
                rs.getObject("effective_at", OffsetDateTime.class),
                rs.getBoolean("is_required"),
                rs.getBoolean("requires_reconsent"),
                rs.getString("content_url"),
                rs.getLong("agreed")));
    }

    @Override
    public List<ValidCount> validAgreed(OffsetDateTime now) {
        return jdbc.query(VALID,
                (rs, row) -> new ValidCount(TermsType.valueOf(rs.getString("type")), rs.getLong("total")),
                now);
    }
}
