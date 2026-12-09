package com.pickong.notification.adapter.out.persistence.query;

import com.pickong.notification.application.dto.PlanReminderTarget;
import com.pickong.notification.application.port.out.PlanReminderQueryPort;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 일정 알림을 보낼 일정을 찾습니다 (#479). 일정 · 장소는 plans · plan_items · places(plan · place), 알림 시각은
 * user_settings(user), 회원 상태는 users(user)를 읽기만 합니다 (blueprint 6.1 조회 예외, {@link NotificationQueryAdapter}와 같음).
 */
@Component
public class PlanReminderQueryAdapter implements PlanReminderQueryPort {

    /**
     * 알릴 시각(remind_at, 한국 시간) = 방문할 날(전날이면 하루 전) + 정각. 설정을 저장한 적이 없으면 기본값(전날 20시, V1 컬럼 기본값과 같음).
     * <ul>
     *   <li>방문할 날은 알릴 시각이 될 수 있는 범위(:fromDate ~ :toDate)로 먼저 좁히고(ix_plans_date_not_done), 정확한 비교는 remind_at으로 합니다</li>
     *   <li>알릴 시각 뒤에 만들었거나 날짜를 옮긴(date_changed_at, #495) 일정은 뺍니다. 저녁에 내일 일정을 만들거나
     *       내일로 옮기자마자 알림이 오지 않게 합니다</li>
     *   <li>보이는 장소: 지워지지 않았고 공개이거나 주인이 만든 장소. 일정 화면(PlanQueryAdapter.SELECT_ITEMS)과 같은 기준이라
     *       <b>일정의 장소 공개 규칙이 바뀌면 이 SQL도 함께 고칩니다.</b></li>
     *   <li>이미 알린 일정은 뺍니다. 저장 쿼리(ux_notifications_once)도 한 번만 넣지만, 매시 실행이 같은 일정을 다시 시도하지 않게 합니다.
     *       날짜를 옮기면 그 일정의 알림을 지우므로(PlanDateChangedListener) 새 날짜에 다시 알립니다</li>
     * </ul>
     */
    private static final String SELECT_DUE = """
            SELECT d.user_id, d.plan_id
              FROM (SELECT p.id AS plan_id, p.user_id, COALESCE(p.date_changed_at, p.created_at) AS date_set_at,
                           (p.plan_date - CASE COALESCE(s.plan_reminder_day, 'DAY_BEFORE') WHEN 'DAY_BEFORE' THEN 1 ELSE 0 END)
                               + make_time(COALESCE(s.plan_reminder_hour, 20), 0, 0) AS remind_at
                      FROM plans p
                      JOIN users u ON u.id = p.user_id AND u.status = 'ACTIVE'
                      LEFT JOIN user_settings s ON s.user_id = p.user_id
                     WHERE p.plan_date BETWEEN :fromDate AND :toDate
                       AND p.status <> 'DONE') d
             WHERE d.remind_at > :since AND d.remind_at <= :now
               AND d.date_set_at < (d.remind_at AT TIME ZONE 'Asia/Seoul')
               AND EXISTS (SELECT 1 FROM plan_items i
                             JOIN places pl ON pl.id = i.place_id
                            WHERE i.plan_id = d.plan_id
                              AND pl.deleted_at IS NULL
                              AND (pl.visibility = 'PUBLIC' OR pl.owner_id = d.user_id))
               AND NOT EXISTS (SELECT 1 FROM notifications n
                                WHERE n.user_id = d.user_id AND n.type = 'PLAN_REMINDER'
                                  AND n.target_type = 'PLAN' AND n.target_id = d.plan_id)
             ORDER BY d.plan_id
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public PlanReminderQueryAdapter(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<PlanReminderTarget> findDue(LocalDateTime since, LocalDateTime now) {
        // remind_at은 방문할 날 - 1일 + 6시 ~ 방문할 날 + 23시이므로, (since, now]에 들 수 있는 방문할 날은 이 범위 안입니다
        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("since", since)
                .addValue("now", now)
                .addValue("fromDate", since.toLocalDate())
                .addValue("toDate", now.toLocalDate().plusDays(1));
        return jdbc.query(SELECT_DUE, params, (rs, row) -> new PlanReminderTarget(rs.getLong("user_id"), rs.getLong("plan_id")));
    }
}
