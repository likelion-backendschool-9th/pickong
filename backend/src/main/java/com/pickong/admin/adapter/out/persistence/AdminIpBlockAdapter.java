package com.pickong.admin.adapter.out.persistence;

import com.pickong.admin.application.port.out.AdminIpBlockPort;
import com.pickong.admin.domain.AdminErrorCode;
import com.pickong.admin.domain.model.AdminIpBlock;
import com.pickong.admin.domain.vo.AdminRole;
import com.pickong.common.error.BusinessException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** admin_ip_blocks (#502) */
@Component
public class AdminIpBlockAdapter implements AdminIpBlockPort {

    private static final String COLUMNS = "id, ip, reason, blocked_by, blocked_by_role, created_at, expires_at, released_at, "
            + "released_by, release_reason";

    private final JdbcTemplate jdbc;

    public AdminIpBlockAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isBlocked(String ip, OffsetDateTime now) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM admin_ip_blocks WHERE ip = ? AND released_at IS NULL
                                  AND (expires_at IS NULL OR expires_at > ?))
                """, Boolean.class, ip, now));
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AdminIpBlock> findOpenByIpForUpdate(String ip) {
        return jdbc.query("SELECT " + COLUMNS + " FROM admin_ip_blocks WHERE ip = ? AND released_at IS NULL FOR UPDATE",
                (rs, row) -> map(rs), ip).stream().findFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AdminIpBlock> findByIdForUpdate(long id) {
        return jdbc.query("SELECT " + COLUMNS + " FROM admin_ip_blocks WHERE id = ? FOR UPDATE", (rs, row) -> map(rs), id)
                .stream().findFirst();
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public AdminIpBlock save(AdminIpBlock block) {
        if (block.getId() != null) {
            jdbc.update("UPDATE admin_ip_blocks SET released_at = ?, released_by = ?, release_reason = ? WHERE id = ?",
                    block.getReleasedAt(), block.getReleasedBy(), block.getReleaseReason(), block.getId());
            return block;
        }
        try {
            Long id = jdbc.queryForObject("""
                    INSERT INTO admin_ip_blocks (ip, reason, blocked_by, blocked_by_role, created_at, expires_at)
                    VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                    """, Long.class, block.getIp(), block.getReason(), block.getBlockedBy(), block.getBlockedByRole().name(),
                    block.getCreatedAt(), block.getExpiresAt());
            return block.toBuilder().id(id).build();
        } catch (DuplicateKeyException e) {
            // 같은 IP를 동시에 막으면 한쪽만 성공합니다 (ux_admin_ip_blocks_open)
            throw new BusinessException(AdminErrorCode.ADMIN_IP_ALREADY_BLOCKED);
        }
    }

    private static final String ROW_SELECT = "SELECT b." + COLUMNS.replace(", ", ", b.") + ", a.username AS blocked_by_username, "
            + "r.username AS released_by_username FROM admin_ip_blocks b JOIN admins a ON a.id = b.blocked_by "
            + "LEFT JOIN admins r ON r.id = b.released_by ";

    @Override
    @Transactional(readOnly = true)
    public List<Row> find(boolean active, OffsetDateTime now, int limit, long offset) {
        String condition = active
                ? "b.released_at IS NULL AND (b.expires_at IS NULL OR b.expires_at > ?)"
                : "(b.released_at IS NOT NULL OR (b.expires_at IS NOT NULL AND b.expires_at <= ?))";
        return jdbc.query(ROW_SELECT + "WHERE " + condition + " ORDER BY b.created_at DESC, b.id DESC LIMIT ? OFFSET ?",
                (rs, row) -> row(rs), now, limit, offset);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Row> findRow(long id) {
        return jdbc.query(ROW_SELECT + "WHERE b.id = ?", (rs, row) -> row(rs), id).stream().findFirst();
    }

    private static Row row(ResultSet rs) throws SQLException {
        return new Row(map(rs), rs.getString("blocked_by_username"), rs.getString("released_by_username"));
    }

    private static AdminIpBlock map(ResultSet rs) throws SQLException {
        return AdminIpBlock.builder()
                .id(rs.getLong("id"))
                .ip(rs.getString("ip"))
                .reason(rs.getString("reason"))
                .blockedBy(rs.getLong("blocked_by"))
                .blockedByRole(AdminRole.valueOf(rs.getString("blocked_by_role")))
                .createdAt(rs.getObject("created_at", OffsetDateTime.class))
                .expiresAt(rs.getObject("expires_at", OffsetDateTime.class))
                .releasedAt(rs.getObject("released_at", OffsetDateTime.class))
                .releasedBy(rs.getObject("released_by", Long.class))
                .releaseReason(rs.getString("release_reason"))
                .build();
    }
}
