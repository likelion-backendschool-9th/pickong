package com.pickong.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * 상가(상권)정보 CSV 적재 스크립트(backend/scripts/store-places, #455)의 SQL을 마이그레이션한 빈 DB에서 실행합니다.
 * load.sh는 prepare.sql → CSV(\copy) → apply.sql을 한 세션에서 보내므로, 여기서도 연결 하나로 같은 순서를 따르고
 * CSV 대신 store_rows에 행을 직접 넣습니다.
 */
@Testcontainers
class StorePlaceLoadScriptTest {

    @Container
    private static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgis/postgis:16-3.5").asCompatibleSubstituteFor("postgres"));

    private static final Path SCRIPTS = Path.of("scripts", "store-places");
    private static final Path CATEGORY_MAPPING = Path.of("..", "place_category_mapping.md");

    private SingleConnectionDataSource session;
    private JdbcTemplate jdbc;

    @BeforeEach
    void migrateIsolatedDatabaseAndPrepare() {
        var containerDataSource = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        String database = "store_places_" + UUID.randomUUID().toString().replace("-", "");
        new JdbcTemplate(containerDataSource).execute("CREATE DATABASE " + database + " TEMPLATE template0");
        String jdbcUrl = POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + database);
        Flyway.configure().dataSource(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
        // 임시 테이블은 세션마다 따로라 연결 하나를 계속 씁니다.
        session = new SingleConnectionDataSource(jdbcUrl, POSTGRES.getUsername(), POSTGRES.getPassword(), true);
        jdbc = new JdbcTemplate(session);
        runScript("prepare.sql");
    }

    @AfterEach
    void closeSession() {
        session.destroy();
    }

    @Test
    void categoryCodesMatchTheMappingDocument() throws IOException {
        Map<String, String> loaded = new HashMap<>();
        jdbc.query("SELECT code, category FROM store_category_codes",
                (RowCallbackHandler) rs -> loaded.put(rs.getString("code"), rs.getString("category")));

        Map<String, String> documented = documentedCategoryCodes();
        assertThat(documented).hasSize(100);
        assertThat(loaded).isEqualTo(documented);
        assertThat(jdbc.queryForList("""
                SELECT DISTINCT m.category FROM store_category_codes m
                LEFT JOIN place_categories c ON c.code = m.category
                WHERE c.code IS NULL
                """, String.class)).isEmpty();
    }

    @Test
    void loadsMappedStoresAsPublicSystemPlacesOnce() {
        store("S1", "스타벅스", "성수점", "I21201", "카페", "성수2가3동",
                "서울특별시 성동구 아차산로 1", "서울특별시 성동구 성수동2가 1", "127.0561", "37.5446");
        store("S2", "명동교자", "", "I20105", "국수/칼국수", "명동",
                "", "서울특별시 중구 명동2가 25-2", "126.9856", "37.5625");
        store("S3", "갤러리다온", " ", "G21801", "예술품 소매업", "역삼1동",
                "서울특별시 강남구 테헤란로 2", "", "127.0331", "37.4999");
        store("S4", "GS25", "잠실점", "G20405", "편의점", "잠실본동",
                "서울특별시 송파구 올림픽로 3", "", "127.0868", "37.5081");
        store("S1", "스타벅스", "성수점", "I21201", "카페", "성수2가3동",
                "서울특별시 성동구 아차산로 1", "", "127.0561", "37.5446");
        // 넣지 않는 행: 제외 코드(유흥 주점), 변환표 밖 업종(부동산), 좌표 없음 · 0 · 범위 밖, 상호명 없음
        store("X1", "유흥", "", "I21101", "일반 유흥 주점", "명동", "주소", "", "126.98", "37.56");
        store("X2", "공인중개사", "", "L10203", "부동산 중개/대리업", "명동", "주소", "", "126.98", "37.56");
        store("X3", "좌표없음", "", "I21201", "카페", "명동", "주소", "", "", "37.56");
        store("X4", "좌표0", "", "I21201", "카페", "명동", "주소", "", "0", "0");
        store("X5", "해외", "", "I21201", "카페", "명동", "주소", "", "139.69", "35.68");
        store("X6", " ", "", "I21201", "카페", "명동", "주소", "", "126.98", "37.56");

        Map<String, Object> first = runApply();
        assertThat(first).containsEntry("csv_rows", 11L).containsEntry("loadable", 4L).containsEntry("added", 4L);

        assertThat(jdbc.queryForList("""
                SELECT e.external_id || '|' || p.name || '|' || p.address || '|' || p.region || '|' || p.category
                       || '|' || p.description || '|' || p.source_type || '|' || p.visibility
                       || '|' || (p.owner_id IS NULL) || '|' || (p.name_jamo IS NOT NULL)
                  FROM places p JOIN place_external_refs e ON e.place_id = p.id AND e.provider = 'SBIZ'
                 ORDER BY e.external_id
                """, String.class)).containsExactly(
                "S1|스타벅스 성수점|서울특별시 성동구 아차산로 1|서울특별시 성동구|CAFE|카페|SYSTEM|PUBLIC|true|true",
                "S2|명동교자|서울특별시 중구 명동2가 25-2|서울특별시 중구|RESTAURANT|국수/칼국수|SYSTEM|PUBLIC|true|true",
                "S3|갤러리다온|서울특별시 강남구 테헤란로 2|서울특별시 강남구|EXHIBITION|예술품 소매업|SYSTEM|PUBLIC|true|true",
                "S4|GS25 잠실점|서울특별시 송파구 올림픽로 3|서울특별시 송파구|SHOP|편의점|SYSTEM|PUBLIC|true|true");
        assertThat(jdbc.queryForObject("""
                SELECT round(ST_Y(p.location::geometry)::numeric, 4) || ',' || round(ST_X(p.location::geometry)::numeric, 4)
                  FROM places p JOIN place_external_refs e ON e.place_id = p.id
                 WHERE e.external_id = 'S1'
                """, String.class)).isEqualTo("37.5446,127.0561");

        // 같은 세션에서 다시 돌려도(다시 적재해도) 이미 넣은 상가는 건너뜁니다.
        runScript("prepare.sql");
        store("S1", "스타벅스", "성수점(이름 바뀜)", "I21201", "카페", "성수2가3동", "주소", "", "127.0561", "37.5446");
        store("S5", "새 가게", "", "I21004", "버거", "성수1가1동", "서울특별시 성동구 성수일로 5", "", "127.05", "37.54");
        Map<String, Object> second = runApply();
        assertThat(second).containsEntry("csv_rows", 2L).containsEntry("loadable", 2L).containsEntry("added", 1L);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM places", Long.class)).isEqualTo(5L);
        assertThat(jdbc.queryForObject("SELECT name FROM places WHERE name LIKE '스타벅스%'", String.class))
                .isEqualTo("스타벅스 성수점");
        assertThat(jdbc.queryForObject("SELECT region FROM places WHERE name = '새 가게'", String.class))
                .isEqualTo("서울특별시 성동구");
    }

    @Test
    void externalRefsAreUniquePerProvider() {
        long place = jdbc.queryForObject("""
                INSERT INTO places (name, category, source_type, location)
                VALUES ('Fixture', 'CAFE', 'SYSTEM', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography)
                RETURNING id
                """, Long.class);
        jdbc.update("INSERT INTO place_external_refs (place_id, provider, external_id) VALUES (?, 'SBIZ', 'A1')", place);
        jdbc.update("INSERT INTO place_external_refs (place_id, provider, external_id) VALUES (?, 'OTHER', 'A1')", place);

        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO place_external_refs (place_id, provider, external_id) VALUES (?, 'SBIZ', 'A1')", place))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO place_external_refs (place_id, provider, external_id) VALUES (?, 'SBIZ', ' ')", place))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private void store(String bizId, String name, String branch, String smallCode, String smallName, String adongName,
                       String roadAddress, String jibunAddress, String lng, String lat) {
        jdbc.update("""
                INSERT INTO store_rows (biz_id, name, branch, small_code, small_name, adong_name,
                                        road_address, jibun_address, lng, lat)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, bizId, name, branch, smallCode, smallName, adongName, roadAddress, jibunAddress, lng, lat);
    }

    private Map<String, Object> runApply() {
        runScript("apply.sql");
        return jdbc.queryForMap("""
                SELECT (SELECT count(*) FROM store_rows) AS csv_rows,
                       (SELECT count(*) FROM store_candidates) AS loadable,
                       (SELECT count(*) FROM store_new) AS added
                """);
    }

    private void runScript(String file) {
        var script = new EncodedResource(new FileSystemResource(SCRIPTS.resolve(file)), StandardCharsets.UTF_8);
        ScriptUtils.executeSqlScript(DataSourceUtils.getConnection(session), script);
    }

    /** place_category_mapping.md 3~6장 표의 소분류코드 → 카테고리 */
    private static Map<String, String> documentedCategoryCodes() throws IOException {
        String document = Files.readString(CATEGORY_MAPPING, StandardCharsets.UTF_8);
        Map<String, String> codes = new HashMap<>();
        for (String category : List.of("CAFE", "RESTAURANT", "SHOP", "EXHIBITION")) {
            Matcher section = Pattern.compile("## \\d+\\. " + category + "\\n(.*?)\\n## ", Pattern.DOTALL)
                    .matcher(document);
            assertThat(section.find()).as("변환표의 %s 장", category).isTrue();
            Matcher row = Pattern.compile("^\\| `([A-Z]\\d{5})` \\|", Pattern.MULTILINE).matcher(section.group(1));
            while (row.find()) {
                codes.put(row.group(1), category);
            }
        }
        return codes;
    }
}
