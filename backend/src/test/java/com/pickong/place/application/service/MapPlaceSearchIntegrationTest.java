package com.pickong.place.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.domain.BoundingBox;
import com.pickong.common.domain.GeoPoint;
import com.pickong.place.application.dto.BuildingScope;
import com.pickong.place.application.dto.MapPlaceSearchItem;
import com.pickong.place.application.port.in.MapPlaceSearchUseCase;
import java.text.Normalizer;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** 지도 장소 검색 SQL (#366). 보이는 조건은 실제 쿼리로 확인합니다. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class MapPlaceSearchIntegrationTest {

    @Autowired
    MapPlaceSearchUseCase search;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        me = user();
        other = user();
    }

    @Test
    @DisplayName("자모 분해 컬럼은 NFKD, 초성 컬럼은 모음 · 받침을 뺀 값")
    void generatedColumns() {
        insert("스타벅스", "CAFE", "PUBLIC", null, 127.0, 37.5, false);

        String jamo = jdbc.queryForObject("SELECT name_jamo FROM places WHERE name = '스타벅스'", String.class);
        String choseong = jdbc.queryForObject("SELECT name_choseong FROM places WHERE name = '스타벅스'", String.class);

        assertThat(jamo).isEqualTo(Normalizer.normalize("스타벅스", Normalizer.Form.NFKD));
        assertThat(choseong).isEqualTo(choseongOf("스타벅스")).isEqualTo(choseongOf("ㅅㅌㅂㅅ"));
    }

    @Test
    @DisplayName("오타 · 초성 · 입력 도중에도 스타벅스를 찾음")
    void typoChoseongAndPrefix() {
        insert("스타벅스", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("커피빈", "CAFE", "PUBLIC", null, 127.1, 37.5, false);

        assertThat(names(null, "스타벗스")).contains("스타벅스").doesNotContain("커피빈");
        assertThat(names(null, "ㅅㅌㅂㅅ")).contains("스타벅스").doesNotContain("커피빈");
        assertThat(names(null, "ㅅㅌ")).contains("스타벅스");
        assertThat(names(null, "스타벅")).contains("스타벅스").doesNotContain("커피빈");
    }

    @Test
    @DisplayName("지점명이 붙은 이름도 오타로 찾고, 앞부분만 비슷한 이름은 뺌")
    void typoInBranchName() {
        insert("스타벅스강남R", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("스타벅스케이스퀘어강남", "CAFE", "PUBLIC", null, 127.1, 37.5, false);
        insert("스타박스", "SHOP", "PUBLIC", null, 127.2, 37.5, false);
        insert("스타", "SHOP", "PUBLIC", null, 127.3, 37.5, false);

        assertThat(names(null, "스타벗스"))
                .contains("스타벅스강남R", "스타벅스케이스퀘어강남")
                .doesNotContain("스타박스", "스타");
    }

    @Test
    @DisplayName("띄어쓰기가 달라도 포함 일치로 찾음")
    void ignoresSpaces() {
        insert("한국맥도날드강남2호점", "RESTAURANT", "PUBLIC", null, 127.0, 37.5, false);
        insert("블루보틀 성수 카페", "CAFE", "PUBLIC", null, 127.1, 37.5, false);
        insert("맥도날드 강남역점", "RESTAURANT", "PUBLIC", null, 127.2, 37.5, false);

        assertThat(names(null, "맥도날드 강남")).containsExactly("맥도날드 강남역점", "한국맥도날드강남2호점");
        assertThat(names(null, "블루보틀성수")).containsExactly("블루보틀 성수 카페");
        assertThat(jdbc.queryForObject("SELECT name_jamo FROM places WHERE name = '블루보틀 성수 카페'", String.class))
                .doesNotContain(" ");
    }

    @Test
    @DisplayName("입력 도중 다음 글자 자음이 받침으로 붙어도 찾음")
    void typingBatchim() {
        insert("블루보틀 성수 카페", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("올리브영 강남대로점", "CAFE", "PUBLIC", null, 127.1, 37.5, false);
        insert("커피빈", "CAFE", "PUBLIC", null, 127.2, 37.5, false);

        assertThat(names(null, "블룹")).contains("블루보틀 성수 카페").doesNotContain("커피빈");
        assertThat(names(null, "올립")).contains("올리브영 강남대로점").doesNotContain("커피빈");
    }

    @Test
    @DisplayName("같은 단계에서는 원래 검색어 일치가 받침을 옮긴 값 일치보다 먼저")
    void originalQueryBeforeTypingBatchim() {
        insert("수서난원", "SHOP", "PUBLIC", null, 131.0, 10.0, false);
        insert("수선실온유", "SHOP", "PUBLIC", null, 131.5, 10.0, false);

        List<String> found = search.search(null, "수선", new GeoPoint(10.0, 131.0), null).stream()
                .map(MapPlaceSearchItem::name)
                .filter(name -> name.equals("수서난원") || name.equals("수선실온유"))
                .toList();

        assertThat(found).containsExactly("수선실온유", "수서난원");
    }

    @Test
    @DisplayName("겹자음 한 글자로 합쳐진 초성도 찾음")
    void compoundChoseong() {
        insert("스타벅스", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("커피빈", "CAFE", "PUBLIC", null, 127.1, 37.5, false);

        assertThat(names(null, "ㅅㅌㅄ")).contains("스타벅스").doesNotContain("커피빈");
    }

    @Test
    @DisplayName("완전 일치, 앞부분 일치, 포함, 유사도 순")
    void rank() {
        insert("스타벅스", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("스타벅스 성수", "CAFE", "PUBLIC", null, 127.1, 37.5, false);
        insert("성수 스타벅스", "CAFE", "PUBLIC", null, 127.2, 37.5, false);
        insert("스타벗스", "CAFE", "PUBLIC", null, 127.3, 37.5, false);

        assertThat(names(null, "스타벅스").stream()
                .filter(name -> name.equals("스타벅스") || name.equals("스타벅스 성수")
                        || name.equals("성수 스타벅스") || name.equals("스타벗스"))
                .toList())
                .containsExactly("스타벅스", "스타벅스 성수", "성수 스타벅스", "스타벗스");
    }

    @Test
    @DisplayName("삭제된 장소와 남의 비공개 장소는 빼고, 내가 만든 비공개 장소는 넣음")
    void visibility() {
        insert("가나다라마바사공개", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("아자차카타파하내것", "CAFE", "PRIVATE", me, 127.1, 37.5, false);
        insert("하늘바람돌고래남것", "CAFE", "PRIVATE", other, 127.2, 37.5, false);
        insert("컴퓨터키보드삭제됨", "CAFE", "PUBLIC", null, 127.3, 37.5, true);

        assertThat(names(me, "가나다라마바사공개")).contains("가나다라마바사공개");
        assertThat(names(me, "아자차카타파하내것")).contains("아자차카타파하내것");
        assertThat(names(me, "하늘바람돌고래남것")).doesNotContain("하늘바람돌고래남것");
        assertThat(names(me, "컴퓨터키보드삭제됨")).doesNotContain("컴퓨터키보드삭제됨");
        assertThat(names(null, "아자차카타파하내것")).doesNotContain("아자차카타파하내것");
        assertThat(names(other, "아자차카타파하내것")).doesNotContain("아자차카타파하내것");
    }

    @Test
    @DisplayName("같은 일치 단계에서는 지도 중심에 가까운 곳이 먼저")
    void distanceWithinSameRank() {
        insert("먼카페온유", "CAFE", "PUBLIC", null, 131.5, 10.0, false);
        insert("가까운카페온유", "CAFE", "PUBLIC", null, 131.0, 10.0, false);

        List<MapPlaceSearchItem> found = search.search(null, "카페온유", new GeoPoint(10.0, 131.0), null).stream()
                .filter(item -> item.name().equals("가까운카페온유") || item.name().equals("먼카페온유"))
                .toList();

        assertThat(found).extracting(MapPlaceSearchItem::name)
                .containsExactly("가까운카페온유", "먼카페온유");
        assertThat(found.get(0).latitude()).isEqualTo(10.0);
        assertThat(found.get(0).longitude()).isEqualTo(131.0);
    }

    @Test
    @DisplayName("지도 중심이 있으면 1km 안의 포함 일치가 멀리 있는 앞부분 · 완전 일치보다 먼저 (#521)")
    void nearBeforeBetterMatchFarAway() {
        // 위도 0.01도 ≈ 1.1km. 홍대에서 '국밥'을 찾을 때 대전 지점(141km)이 홍대점(0km)보다 앞에 오던 문제
        insert("근처온유국밥", "RESTAURANT", "PUBLIC", null, 131.0, 10.0, false);
        insert("온유국밥", "RESTAURANT", "PUBLIC", null, 131.0, 11.0, false);
        insert("온유국밥대전점", "RESTAURANT", "PUBLIC", null, 131.0, 10.5, false);
        insert("온유국밥옆동네점", "RESTAURANT", "PUBLIC", null, 131.0, 10.02, false);

        assertThat(nearNames("온유국밥", new GeoPoint(10.0, 131.0), "온유국밥"))
                .containsExactly("근처온유국밥", "온유국밥옆동네점", "온유국밥대전점", "온유국밥");
        // 지도 중심이 없으면(장소 고르기) 지금처럼 이름이 잘 맞는 순
        assertThat(names(null, "온유국밥").stream().filter(name -> name.contains("온유국밥")))
                .containsExactly("온유국밥", "온유국밥대전점", "온유국밥옆동네점", "근처온유국밥");
    }

    @Test
    @DisplayName("같은 1km 묶음 안에서는 완전 일치 › 앞부분 › 포함 순 (#521)")
    void matchRankWithinSameBucket() {
        insert("동네온유카페", "CAFE", "PUBLIC", null, 131.0, 10.001, false);
        insert("온유카페2호점", "CAFE", "PUBLIC", null, 131.0, 10.003, false);
        insert("온유카페", "CAFE", "PUBLIC", null, 131.0, 10.005, false);

        assertThat(nearNames("온유카페", new GeoPoint(10.0, 131.0), "온유카페"))
                .containsExactly("온유카페", "온유카페2호점", "동네온유카페");
    }

    @Test
    @DisplayName("지도 중심이 있어도 오타로만 걸린 곳은 가까워도 이름으로 찾은 곳 뒤 (#521)")
    void typoAfterNameMatchEvenIfNear() {
        insert("스타벗스온유", "CAFE", "PUBLIC", null, 131.0, 10.0, false);
        insert("스타벅스온유", "CAFE", "PUBLIC", null, 131.0, 10.5, false);

        assertThat(nearNames("스타벅스온유", new GeoPoint(10.0, 131.0), "온유"))
                .containsExactly("스타벅스온유", "스타벗스온유");
    }

    @Test
    @DisplayName("최대 20곳 (#432 · #521)")
    void limit() {
        for (int i = 1; i <= 25; i++) {
            insert("개수제한장소" + i, "CAFE", "PUBLIC", null, 128.0 + i * 0.01, 36.0, false);
        }

        List<String> found = names(null, "개수제한장소");

        assertThat(found).hasSize(20).hasSize(MapPlaceSearchUseCase.MAX_RESULTS);
        assertThat(found).allMatch(name -> name.startsWith("개수제한장소"));
    }

    @Test
    @DisplayName("자음 한 글자(ㅂ · ㅆ)는 검색하지 않고, 겹자음 ㅄ · 한 음절 · 영문 · 숫자 한 글자는 검색함 (#432)")
    void singleConsonantNotSearched() {
        insert("ㅂ자음장소", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("버스정류장앞", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("성수a카페1", "CAFE", "PUBLIC", null, 127.0, 37.5, false);

        assertThat(names(null, "ㅂ")).isEmpty();
        assertThat(names(null, " ㅂ ")).isEmpty();
        assertThat(names(null, "ㅆ")).isEmpty();
        assertThat(names(null, "ㅄ")).contains("버스정류장앞");
        assertThat(names(null, "성")).contains("성수a카페1");
        assertThat(names(null, "a")).contains("성수a카페1");
        assertThat(names(null, "1")).contains("성수a카페1");
    }

    @Test
    @DisplayName("역은 검색어에 역이 있을 때만")
    void stationsOnlyWhenQueryContainsStation() {
        insert("픽콩테스트역", "STATION", "PUBLIC", null, 127.0, 37.5, false);
        insert("픽콩테스트역카페", "CAFE", "PUBLIC", null, 127.1, 37.5, false);

        assertThat(names(null, "픽콩테스트")).containsExactly("픽콩테스트역카페");
        assertThat(names(null, "픽콩테스트역")).containsExactly("픽콩테스트역", "픽콩테스트역카페");
    }

    @Test
    @DisplayName("검색어의 % · _ · \\는 글자 그대로 찾음 (LIKE 이스케이프, #370)")
    void likeWildcardsAreLiteral() {
        insert("픽콩할인50%카페", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("픽콩메뉴a_b", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("픽콩경로c\\d", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("픽콩보통이름", "CAFE", "PUBLIC", null, 127.0, 37.5, false);

        // 한 글자라 오타 조건은 보지 않음: 이스케이프가 빠지면 %와 _는 모든 이름에 걸림
        assertThat(names(null, "%")).contains("픽콩할인50%카페").allMatch(name -> name.contains("%"));
        assertThat(names(null, "_")).contains("픽콩메뉴a_b").allMatch(name -> name.contains("_"));
        assertThat(names(null, "\\")).contains("픽콩경로c\\d").allMatch(name -> name.contains("\\"));
    }

    @Test
    @DisplayName("자모 3자 미만 검색어(카 = ㅋㅏ, ㅍㅋ)도 포함 일치로 찾음 (오타 조건은 보지 않음, #370). 자음 한 글자 ㅋ은 검색하지 않음 (#432)")
    void shortQueries() {
        insert("픽콩카", "CAFE", "PUBLIC", null, 127.0, 37.5, false);

        assertThat(names(null, "카")).contains("픽콩카");
        assertThat(names(null, "ㅍㅋ")).contains("픽콩카");
        assertThat(names(null, "ㅋ")).isEmpty();
    }

    @Test
    @DisplayName("초성으로 이름 전체가 같으면 완전 일치라 앞부분 일치보다 먼저 (#429 리뷰)")
    void choseongExactMatchFirst() {
        // 같은 단계였다면 id순이라 먼저 넣은 콩온유카페가 먼저
        insert("콩온유카페", "CAFE", "PUBLIC", null, 127.0, 37.5, false);
        insert("콩온유", "CAFE", "PUBLIC", null, 127.0, 37.5, false);

        assertThat(names(null, "ㅋㅇㅇ").stream().filter(name -> name.startsWith("콩온유")))
                .containsExactly("콩온유", "콩온유카페");
    }

    @Test
    @DisplayName("건물 범위: 주소가 같고 건물 영역 안(경계 포함)의 장소만 찾고, 영역 밖은 가까워도 뺌 (#264)")
    void buildingScope() {
        String address = "픽콩로 300";
        // 건물 영역: 경도 131.0000~131.0010, 위도 10.0000~10.0010 (위도 0.0001도 ≈ 11m).
        // 프론트가 보이는 장소들의 좌표를 꼭 맞게 감싸 보내므로, 가장자리 장소는 경계 위에 있음
        BuildingScope building = new BuildingScope(address, new BoundingBox(131.0000, 10.0000, 131.0010, 10.0010));
        insertAt("픽콩건물카페 안", " " + address + " ", "PUBLIC", null, 131.0005, 10.0005, false);
        insertAt("픽콩건물카페 가장자리", address, "PUBLIC", null, 131.0010, 10.0010, false);
        insertAt("픽콩건물카페 반대 가장자리", address, "PUBLIC", null, 131.0000, 10.0000, false);
        insertAt("픽콩건물카페 5m 밖", address, "PUBLIC", null, 131.0005, 10.00105, false);
        insertAt("픽콩건물카페 30m 밖", address, "PUBLIC", null, 131.0005, 10.0013, false);
        insertAt("픽콩건물카페 옆 건물", "픽콩로 302", "PUBLIC", null, 131.0005, 10.0005, false);
        insertAt("픽콩건물카페 주소 없음", null, "PUBLIC", null, 131.0005, 10.0005, false);
        insertAt("픽콩건물카페 내 비공개", address, "PRIVATE", me, 131.0005, 10.0005, false);
        insertAt("픽콩건물카페 남 비공개", address, "PRIVATE", other, 131.0005, 10.0005, false);
        insertAt("픽콩건물카페 삭제됨", address, "PUBLIC", null, 131.0005, 10.0005, true);

        List<String> found = search.search(me, "픽콩건물카페", null, building).stream()
                .map(MapPlaceSearchItem::name)
                .toList();

        assertThat(found).containsExactlyInAnyOrder(
                "픽콩건물카페 안", "픽콩건물카페 가장자리", "픽콩건물카페 반대 가장자리", "픽콩건물카페 내 비공개");
        // 범위가 없으면 지금처럼 전체에서 찾음
        assertThat(names(me, "픽콩건물카페")).contains("픽콩건물카페 30m 밖", "픽콩건물카페 옆 건물");
    }

    @Test
    @DisplayName("건물 범위 안에서도 오타 · 초성 검색과 순위 규칙은 같음")
    void buildingScopeKeepsSearchRules() {
        BuildingScope building = new BuildingScope("픽콩로 400", new BoundingBox(132.0, 11.0, 132.0005, 11.0005));
        insertAt("스타벅스픽콩점", "픽콩로 400", "PUBLIC", null, 132.0002, 11.0002, false);
        insertAt("스타벅스", "픽콩로 400", "PUBLIC", null, 132.0003, 11.0003, false);
        insertAt("스타벅스", "다른로 1", "PUBLIC", null, 132.0003, 11.0003, false);

        assertThat(search.search(null, "ㅅㅌㅂㅅ", null, building)).extracting(MapPlaceSearchItem::name)
                .containsExactly("스타벅스", "스타벅스픽콩점");
        assertThat(search.search(null, "스타벗스", null, building)).extracting(MapPlaceSearchItem::address)
                .containsOnly("픽콩로 400");
    }

    /** 지도 중심으로 찾은 결과 중 이 테스트가 넣은 장소(이름에 marker가 있는 곳)만 */
    private List<String> nearNames(String query, GeoPoint center, String marker) {
        return search.search(null, query, center, null).stream()
                .map(MapPlaceSearchItem::name)
                .filter(name -> name.contains(marker))
                .toList();
    }

    private List<String> names(Long viewerId, String query) {
        return search.search(viewerId, query, null, null).stream().map(MapPlaceSearchItem::name).toList();
    }

    private long user() {
        String username = "p" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    private void insertAt(String name, String address, String visibility, Long ownerId,
            double longitude, double latitude, boolean deleted) {
        jdbc.update("""
                INSERT INTO places (source_type, name, address, location, category, visibility, owner_id, deleted_at)
                VALUES (?, ?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, 'CAFE', ?, ?, CASE WHEN ? THEN now() END)
                """,
                ownerId == null ? "SYSTEM" : "CUSTOM",
                name, address, longitude, latitude, visibility, ownerId, deleted);
    }

    private void insert(String name, String category, String visibility, Long ownerId,
            double longitude, double latitude, boolean deleted) {
        jdbc.update("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id, deleted_at)
                VALUES (?, ?, ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?, ?, ?, CASE WHEN ? THEN now() END)
                """,
                ownerId == null ? "SYSTEM" : "CUSTOM",
                name, longitude, latitude, category, visibility, ownerId, deleted);
    }

    /** 자모 분해(공백 제거)에서 중성 · 종성을 뺀 값. 마이그레이션 {@code place_name_choseong}과 같은 규칙입니다. */
    private static String choseongOf(String name) {
        String jamo = Normalizer.normalize(name.toLowerCase(), Normalizer.Form.NFKD).replaceAll("\\s+", "");
        return jamo.replaceAll("[\u1161-\u1175\u11A8-\u11C2]", "");
    }
}
