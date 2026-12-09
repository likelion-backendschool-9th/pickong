package com.pickong.savedplace.adapter.in.web;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET /places/{placeId}: 회원 장소 상세 (common_blueprint.md 회원 공개 상세).
 * 실제 보안 필터, 장소 상세 SQL(place 모듈)과 본인 저장 조회(SavedPlaceQueryAdapter)를 함께 확인합니다.
 * 비인증 401, 잘못된 UUID 400, 미존재 · 남의 PRIVATE · 소프트 삭제 404가 계약입니다(내가 만든 PRIVATE 장소는 200, #312). PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class MemberPlaceDetailControllerIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    @DisplayName("비로그인은 401")
    void requiresLogin() throws Exception {
        UUID place = publicId(insertPlace("공개 장소", "PUBLIC", null));

        mvc.perform(api(get("/api/v1/places/" + place)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("UUID가 아닌 id는 400 INVALID_INPUT")
    void invalidId() throws Exception {
        long me = insertUser();

        mvc.perform(detail(me, "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
    }

    @Test
    @DisplayName("없는 장소는 404 PLACE_NOT_FOUND")
    void notFound() throws Exception {
        long me = insertUser();

        mvc.perform(detail(me, UUID.randomUUID().toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
    }

    @Test
    @DisplayName("소프트 삭제된 장소는 404")
    void deleted() throws Exception {
        long me = insertUser();
        long place = insertPlace("삭제된 장소", "PUBLIC", null);
        jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", place);

        mvc.perform(detail(me, publicId(place).toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
    }

    @Test
    @DisplayName("PRIVATE 장소는 404")
    void privatePlace() throws Exception {
        long me = insertUser();
        long other = insertUser();
        long place = insertPlace("남의 비공개", "PRIVATE", other);

        mvc.perform(detail(me, publicId(place).toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
    }

    @Test
    @DisplayName("내가 만든 비공개 장소(내 장소, #312)는 만든 사람에게만 200")
    void ownPrivatePlace() throws Exception {
        long me = insertUser();
        long other = insertUser();
        long place = insertPlace("내 비공개 장소", "PRIVATE", me);

        mvc.perform(detail(me, publicId(place).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.place.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.place.isCustom").value(true));
        mvc.perform(detail(other, publicId(place).toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PLACE_NOT_FOUND"));
    }

    @Test
    @DisplayName("내가 직접 등록한 장소면 isOwner=true와 설명을 담아 수정 화면을 채울 수 있다 (#505)")
    void ownerAndDescription() throws Exception {
        long me = insertUser();
        long mine = insertPlace("내 장소", "PRIVATE", me);
        jdbc.update("UPDATE places SET description = '노을이 예쁜 벤치' WHERE id = ?", mine);

        mvc.perform(detail(me, publicId(mine).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isOwner").value(true))
                .andExpect(jsonPath("$.place.description").value("노을이 예쁜 벤치"));
    }

    @Test
    @DisplayName("SYSTEM 장소와 남이 만든 장소는 isOwner=false, 설명은 있으면 그대로 · 없으면 null (#505)")
    void notOwner() throws Exception {
        long me = insertUser();
        long other = insertUser();
        long system = insertPlace("공개 장소", "PUBLIC", null);
        // 남의 CUSTOM 장소를 볼 수 있는 경우(게시물에 올라간 장소 등)를 공개 범위로 대신 만듭니다
        long othersPlace = insertPlace("남의 장소", "PUBLIC", other);
        jdbc.update("UPDATE places SET description = '남이 쓴 설명' WHERE id = ?", othersPlace);

        mvc.perform(detail(me, publicId(system).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isOwner").value(false))
                .andExpect(jsonPath("$.place.description").isEmpty());
        // 볼 수 있는 남의 장소는 내 장소가 아니어도 설명을 그대로 보여 줍니다
        mvc.perform(detail(me, publicId(othersPlace).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.place.isCustom").value(true))
                .andExpect(jsonPath("$.isOwner").value(false))
                .andExpect(jsonPath("$.place.description").value("남이 쓴 설명"));
    }

    @Test
    @DisplayName("저장하지 않은 공개 장소는 장소 정보와 saved=null, 영업시간 없으면 빈 배열")
    void publicPlaceNotSaved() throws Exception {
        long me = insertUser();
        long place = insertPlace("공개 장소", "PUBLIC", null);
        UUID id = publicId(place);

        mvc.perform(detail(me, id.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.place.id").value(id.toString()))
                .andExpect(jsonPath("$.place.name").value("공개 장소"))
                .andExpect(jsonPath("$.place.category").value("CAFE"))
                .andExpect(jsonPath("$.place.visibility").value("PUBLIC"))
                .andExpect(jsonPath("$.place.lat").value(37.5))
                .andExpect(jsonPath("$.place.lng").value(127.0))
                .andExpect(jsonPath("$.place.isCustom").value(false))
                .andExpect(jsonPath("$.saved").isEmpty())
                .andExpect(jsonPath("$.weeklyHours", hasSize(0)))
                .andExpect(jsonPath("$.hoursExceptions", hasSize(0)));
    }

    @Test
    @DisplayName("본인이 저장한 장소면 saved에 본인 기록을 담고, 다른 회원의 저장은 섞이지 않는다")
    void savedByMe() throws Exception {
        long me = insertUser();
        long other = insertUser();
        long place = insertPlace("저장한 장소", "PUBLIC", null);
        long mySave = save(me, place, "VISITED", "내 메모");
        save(other, place, "WANT_TO_GO", "남의 메모");

        mvc.perform(detail(me, publicId(place).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.id").value(String.valueOf(mySave)))
                .andExpect(jsonPath("$.saved.visitStatus").value("VISITED"))
                .andExpect(jsonPath("$.saved.memo").value("내 메모"))
                .andExpect(jsonPath("$.saved.place.id").value(publicId(place).toString()));

        mvc.perform(detail(other, publicId(place).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.visitStatus").value("WANT_TO_GO"))
                .andExpect(jsonPath("$.saved.memo").value("남의 메모"));
    }

    @Test
    @DisplayName("정기 영업시간과 날짜별 예외를 함께 돌려준다")
    void businessHours() throws Exception {
        long me = insertUser();
        long place = insertPlace("영업시간 있는 장소", "PUBLIC", null);
        jdbc.update("""
                INSERT INTO place_business_hours (place_id, day_of_week, open_time, close_time, is_closed)
                VALUES (?, 1, 540, 1320, FALSE), (?, 0, 0, 0, TRUE)
                """, place, place);
        jdbc.update("""
                INSERT INTO place_hours_exceptions (place_id, exception_date, is_closed, note)
                VALUES (?, DATE '2026-12-25', TRUE, '성탄절 휴무')
                """, place);

        mvc.perform(detail(me, publicId(place).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.weeklyHours", hasSize(2)))
                .andExpect(jsonPath("$.weeklyHours[0].dayOfWeek").value(0))
                .andExpect(jsonPath("$.weeklyHours[0].closed").value(true))
                .andExpect(jsonPath("$.weeklyHours[1].dayOfWeek").value(1))
                .andExpect(jsonPath("$.weeklyHours[1].openTime").value(540))
                .andExpect(jsonPath("$.weeklyHours[1].closeTime").value(1320))
                .andExpect(jsonPath("$.hoursExceptions", hasSize(1)))
                .andExpect(jsonPath("$.hoursExceptions[0].exceptionDate").value("2026-12-25"))
                .andExpect(jsonPath("$.hoursExceptions[0].closed").value(true))
                .andExpect(jsonPath("$.hoursExceptions[0].note").value("성탄절 휴무"));
    }

    private MockHttpServletRequestBuilder detail(long userId, String placeId) {
        return api(get("/api/v1/places/" + placeId)).with(authentication(member(userId)));
    }

    private long insertUser() {
        String username = "d" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject(
                "INSERT INTO users (username, email) VALUES (?, ?) RETURNING id", Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private long insertPlace(String name, String visibility, Long ownerId) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id)
                VALUES (?, ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', ?, ?)
                RETURNING id
                """, Long.class, ownerId == null ? "SYSTEM" : "CUSTOM", name, visibility, ownerId);
    }

    @Test
    @DisplayName("저장한 장소면 saved에 저장 목록과 같은 제보 정보를 담는다 (#524)")
    void savedPlaceCarriesSubmissionInfo() throws Exception {
        long me = insertUser();
        long mine = insertPlace("내 장소", "PRIVATE", me);
        long system = insertPlace("공개 장소", "PUBLIC", null);
        save(me, mine, "WANT_TO_GO", null);
        save(me, system, "WANT_TO_GO", null);

        mvc.perform(detail(me, publicId(mine).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.canSubmitPlace").value(true))
                .andExpect(jsonPath("$.saved.submissionStatus").doesNotExist())
                .andExpect(jsonPath("$.saved.submissionRejectReason").doesNotExist());
        mvc.perform(detail(me, publicId(system).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved.canSubmitPlace").value(false))
                .andExpect(jsonPath("$.saved.submissionStatus").doesNotExist());

        insertSubmission(me, publicId(mine), "REJECTED", "주소가 달라요", "2026-12-01T00:00:00Z");
        mvc.perform(detail(me, publicId(mine).toString()))
                .andExpect(jsonPath("$.saved.canSubmitPlace").value(true))
                .andExpect(jsonPath("$.saved.submissionStatus").value("REJECTED"))
                .andExpect(jsonPath("$.saved.submissionRejectReason").value("주소가 달라요"));

        insertSubmission(me, publicId(mine), "PENDING", null, "2026-12-02T00:00:00Z");
        mvc.perform(detail(me, publicId(mine).toString()))
                .andExpect(jsonPath("$.saved.canSubmitPlace").value(false))
                .andExpect(jsonPath("$.saved.submissionStatus").value("PENDING"))
                .andExpect(jsonPath("$.saved.submissionRejectReason").doesNotExist());
    }

    @Test
    @DisplayName("저장하지 않은 내 장소는 saved=null이라 제보 정보도 없다 (#524)")
    void unsavedPlaceHasNoSubmissionInfo() throws Exception {
        long me = insertUser();
        long mine = insertPlace("저장 안 한 내 장소", "PRIVATE", me);

        mvc.perform(detail(me, publicId(mine).toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.saved").isEmpty());
    }

    private void insertSubmission(long userId, UUID source, String status, String rejectReason, String submittedAt) {
        boolean reviewed = !"PENDING".equals(status);
        jdbc.update("""
                INSERT INTO place_submissions (submitter_user_id, source_place_public_id, name, category, location,
                                               status, submitted_at, reviewer_admin_id, reviewed_at, reject_reason)
                VALUES (?, ?, '제보', 'CAFE', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography,
                        ?, ?::timestamptz, ?, ?::timestamptz, ?)
                """, userId, source, status, submittedAt, reviewed ? 1L : null, reviewed ? submittedAt : null, rejectReason);
    }

    private UUID publicId(long placeId) {
        return jdbc.queryForObject("SELECT public_id FROM places WHERE id = ?", UUID.class, placeId);
    }

    private long save(long userId, long placeId, String visitStatus, String memo) {
        return jdbc.queryForObject("""
                INSERT INTO saved_places (user_id, place_id, source_type, visit_status, memo)
                VALUES (?, ?, 'SEARCH', ?, ?)
                RETURNING id
                """, Long.class, userId, placeId, visitStatus, memo);
    }

    private static MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder builder) {
        return builder.servletPath("/api/v1");
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
