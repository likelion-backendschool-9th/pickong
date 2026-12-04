package com.pickong.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pickong.TestcontainersConfiguration;
import com.pickong.analytics.application.dto.AdminExplore;
import com.pickong.analytics.application.port.in.AdminExploreQueryUseCase;
import com.pickong.common.error.BusinessException;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class AdminExploreIntegrationTest {

    @Autowired
    private AdminExploreQueryUseCase explore;
    @Autowired
    private JdbcTemplate jdbc;

    private final String name = "x_" + UUID.randomUUID().toString().substring(0, 8);

    @Test
    @DisplayName("지역 경계는 시군구마다 GeoJSON으로 준다")
    void shapes() {
        assertThat(explore.regionShapes()).hasSizeGreaterThan(200)
                .anySatisfy(shape -> {
                    assertThat(shape.name()).isEqualTo("서울특별시 마포구");
                    assertThat(shape.geometry()).contains("Polygon").contains("coordinates");
                });
    }

    @Test
    @DisplayName("최근 활동은 최신순이고, 새 가입과 게시물이 들어 있다")
    void activity() {
        long user = user();
        jdbc.update("INSERT INTO feeds (user_id, content) VALUES (?, '글')", user);

        assertThat(explore.recentActivity()).hasSizeLessThanOrEqualTo(12)
                .isSortedAccordingTo((a, b) -> b.at().compareTo(a.at()))
                .filteredOn(event -> name.equals(event.username()))
                .extracting(AdminExplore.Event::type)
                .containsExactlyInAnyOrder(AdminExplore.EventType.SIGNUP, AdminExplore.EventType.FEED);
    }

    @Test
    @DisplayName("비공개, 숨긴 게시물과 숨긴 댓글은 최근 활동에 나오지 않는다")
    void activityHidesPrivate() {
        long user = user();
        jdbc.update("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '비공개', 'PRIVATE')", user);
        jdbc.update("INSERT INTO feeds (user_id, content, hidden_at) VALUES (?, '숨김', now())", user);
        long open = jdbc.queryForObject("INSERT INTO feeds (user_id, content) VALUES (?, '공개') RETURNING id", Long.class, user);
        jdbc.update("INSERT INTO comments (feed_id, user_id, content, hidden_at) VALUES (?, ?, '숨긴 댓글', now())", open, user);

        assertThat(explore.recentActivity()).filteredOn(event -> name.equals(event.username()))
                .extracting(AdminExplore.Event::type)
                .containsExactlyInAnyOrder(AdminExplore.EventType.SIGNUP, AdminExplore.EventType.FEED);
    }

    @Test
    @DisplayName("시간대 분포는 한국 시간의 요일과 시각으로 세고, 정해진 기간만 받는다")
    void heatmap() {
        long user = user();
        // 어제 한국 시간 09:30
        jdbc.update("""
                INSERT INTO feeds (user_id, content, created_at)
                VALUES (?, '아침', (date_trunc('day', now() AT TIME ZONE 'Asia/Seoul') - INTERVAL '1 day' + INTERVAL '9 hours 30 minutes') AT TIME ZONE 'Asia/Seoul')
                """, user);
        int yesterday = jdbc.queryForObject(
                "SELECT extract(isodow FROM (now() AT TIME ZONE 'Asia/Seoul') - INTERVAL '1 day')::int", Integer.class);

        assertThat(explore.heatmap(7).cells()).anyMatch(cell -> cell.dayOfWeek() == yesterday && cell.hour() == 9 && cell.count() >= 1);
        assertThatThrownBy(() -> explore.heatmap(14)).isInstanceOf(BusinessException.class);
    }

    private long user() {
        return jdbc.queryForObject("INSERT INTO users (username) VALUES (?) RETURNING id", Long.class, name);
    }
}
