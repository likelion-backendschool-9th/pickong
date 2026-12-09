package com.pickong.collection.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.collection.application.port.in.PurchaseGrantUseCase;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

/**
 * GET · PUT · DELETE /collections/{collectionId} (#286): 실제 보안 필터(비로그인 상세 허용), 상세 SQL
 * (장소 · savedByMe · 소유자 상태), 행 잠금 수정 · 소프트 삭제, 수정하면서 장소 빼기(#288)를 함께 확인합니다.
 * 테스트마다 롤백합니다. PostGIS 컨테이너가 필요합니다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CollectionDetailIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    EntityManager entities;

    @Autowired
    PurchaseGrantUseCase grants;

    private long owner;
    private String ownerName;
    private long viewer;

    @BeforeEach
    void setUp() {
        ownerName = randomUsername();
        owner = insertUser(ownerName, "서연");
        viewer = insertUser(randomUsername(), null);
    }

    // ── GET ─────────────────────────────────────────────

    @Nested
    @DisplayName("상세 조회")
    class Detail {

        @Test
        @DisplayName("소유자: 비공개도 전체, CollectionDetailDto 모양 (장소는 순서대로, PlaceDto + savedByMe)")
        void ownerSeesFullDetail() throws Exception {
            Ref c = insertCollection(owner, "성수 카페", "PRIVATE");
            jdbc.update("UPDATE collections SET description = '조용한 곳', pin_icon = 'coffee', is_listed = FALSE WHERE id = ?", c.id());
            long second = insertPlace("두 번째", "https://img/2.jpg", "PUBLIC", null);
            long first = insertPlace("첫 번째", null, "PUBLIC", null);
            addPlace(c.id(), owner, second, 1);
            addPlace(c.id(), owner, first, 0);
            String firstPublicId = placePublicId(first);
            String ownerPublicId = jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM users WHERE id = ?", String.class, owner);

            detail(owner, c.publicId())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(c.publicId()))
                    .andExpect(jsonPath("$.owner.id").value(ownerPublicId))
                    .andExpect(jsonPath("$.owner.username").value(ownerName))
                    .andExpect(jsonPath("$.owner.nickname").value("서연"))
                    .andExpect(jsonPath("$.title").value("성수 카페"))
                    .andExpect(jsonPath("$.description").value("조용한 곳"))
                    .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                    .andExpect(jsonPath("$.pinColor").value("GREEN"))
                    .andExpect(jsonPath("$.pinIcon").value("coffee"))
                    .andExpect(jsonPath("$.isListed").value(false))
                    .andExpect(jsonPath("$.isMine").value(true))
                    .andExpect(jsonPath("$.isLocked").value(false))
                    .andExpect(jsonPath("$.isPurchased").value(false))
                    .andExpect(jsonPath("$.coverImageUrl").value("https://img/2.jpg"))
                    .andExpect(jsonPath("$.lockedPlaceCount").value(0))
                    .andExpect(jsonPath("$.places[*].name", contains("첫 번째", "두 번째")))
                    .andExpect(jsonPath("$.places[0].id").value(firstPublicId))
                    .andExpect(jsonPath("$.places[0].lat").value(37.5))
                    .andExpect(jsonPath("$.places[0].lng").value(127.0))
                    .andExpect(jsonPath("$.places[0].category").value("CAFE"))
                    .andExpect(jsonPath("$.places[0].isCustom").value(false))
                    .andExpect(jsonPath("$.places[0].visibility").value("PUBLIC"))
                    .andExpect(jsonPath("$.places[0].businessHours").value(nullValue()))
                    // 소유자는 담은 장소를 저장해 둔 상태
                    .andExpect(jsonPath("$.places[0].savedByMe").value(true));
        }

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"PUBLIC, 200", "FOLLOWERS, 404", "PRIVATE, 404"})
        @DisplayName("비로그인: 로그인 없이 열 수 있고, 전체 공개만 보인다")
        void anonymous(String visibility, int expected) throws Exception {
            Ref c = insertCollection(owner, "공유", visibility);
            addPlace(c.id(), owner, insertPlace("장소", null, "PUBLIC", null), 0);

            ResultActions result = mvc.perform(get("/api/v1/collections/" + c.publicId()).servletPath("/api/v1"))
                    .andExpect(status().is(expected));
            if (expected == 200) {
                result.andExpect(jsonPath("$.isMine").value(false))
                        .andExpect(jsonPath("$.places[0].savedByMe").value(false));
            } else {
                result.andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
            }
        }

        @Test
        @DisplayName("팔로워는 팔로워 공개까지, 팔로우하지 않으면 404")
        void followersOnly() throws Exception {
            Ref c = insertCollection(owner, "팔로워", "FOLLOWERS");

            detail(viewer, c.publicId()).andExpect(status().isNotFound());
            jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", viewer, owner);
            detail(viewer, c.publicId()).andExpect(status().isOk());
        }

        @Test
        @DisplayName("차단 사이: 누가 차단했든 전체 공개도 404")
        void blocked() throws Exception {
            Ref c = insertCollection(owner, "공개", "PUBLIC");

            jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", owner, viewer);
            detail(viewer, c.publicId()).andExpect(status().isNotFound());
            jdbc.update("DELETE FROM user_blocks WHERE blocker_id = ?", owner);
            jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", viewer, owner);
            detail(viewer, c.publicId()).andExpect(status().isNotFound());
        }

        @Test
        @DisplayName("관리자 숨김은 소유자만 보고, 삭제된 컬렉션은 소유자에게도 404")
        void hiddenAndDeleted() throws Exception {
            Ref hidden = insertCollection(owner, "숨김", "PUBLIC");
            jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden.id());
            Ref deleted = insertCollection(owner, "삭제", "PUBLIC");
            jdbc.update("UPDATE collections SET deleted_at = now() WHERE id = ?", deleted.id());

            detail(owner, hidden.publicId()).andExpect(status().isOk());
            detail(viewer, hidden.publicId()).andExpect(status().isNotFound());
            detail(owner, deleted.publicId())
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
        }

        @Test
        @DisplayName("유료: 남은 앞 2곳 + 잠긴 수, 소유자는 전체")
        void paidPreview() throws Exception {
            Ref c = insertCollection(owner, "유료", "PUBLIC");
            jdbc.update("UPDATE collections SET price = 3000 WHERE id = ?", c.id());
            for (int i = 0; i < 4; i++) {
                addPlace(c.id(), owner, insertPlace("장소" + i, null, "PUBLIC", null), i);
            }

            detail(viewer, c.publicId())
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.isLocked").value(true))
                    .andExpect(jsonPath("$.price").value(3000))
                    .andExpect(jsonPath("$.places[*].name", contains("장소0", "장소1")))
                    .andExpect(jsonPath("$.lockedPlaceCount").value(2));
            detail(owner, c.publicId())
                    .andExpect(jsonPath("$.isLocked").value(false))
                    .andExpect(jsonPath("$.places", hasSize(4)))
                    .andExpect(jsonPath("$.lockedPlaceCount").value(0));
        }


        @ParameterizedTest
        @ValueSource(ints = {0, 1, 2, 3, 5})
        void paidPreviewCountsOnlyEligiblePublicPlaces(int eligible) throws Exception {
            Ref c = insertCollection(owner, "preview bounds", "PUBLIC");
            jdbc.update("UPDATE collections SET price = 3500 WHERE id = ?", c.id());
            long deleted = insertPlace("DELETED_PREVIEW_FIXTURE", null, "PUBLIC", null);
            addPlace(c.id(), owner, deleted, 0);
            jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", deleted);
            addPlace(c.id(), owner, insertPlace("PRIVATE_PREVIEW_FIXTURE", null, "PRIVATE", viewer), 1);
            for (int j = 0; j < eligible; j++) {
                addPlace(c.id(), owner, insertPlace("public-preview-" + j, null, "PUBLIC", null), j + 2);
            }

            for (Long user : java.util.Arrays.asList(null, viewer)) {
                String response = detail(user, c.publicId()).andExpect(status().isOk())
                        .andExpect(jsonPath("$.places", hasSize(Math.min(2, eligible))))
                        .andExpect(jsonPath("$.lockedPlaceCount").value(Math.max(0, eligible - 2)))
                        .andExpect(jsonPath("$.placeCount").value(eligible))
                        .andExpect(jsonPath("$.saleStatus").value("PAUSED"))
                        .andExpect(jsonPath("$.canPurchase").value(false))
                        .andExpect(jsonPath("$.isPurchased").value(false))
                        .andReturn().getResponse().getContentAsString();
                assertThat(response).doesNotContain("DELETED_PREVIEW_FIXTURE", "PRIVATE_PREVIEW_FIXTURE");
            }
        }

        @Test
        void paidCoverAndHttpResponseNeverDiscloseThirdPlace() throws Exception {
            Ref c = insertCollection(owner, "preview cover", "PUBLIC");
            jdbc.update("UPDATE collections SET price = 3500 WHERE id = ?", c.id());
            long first = insertPlace("Shown first", null, "PUBLIC", null);
            long second = insertPlace("Shown second", null, "PUBLIC", null);
            long locked = insertPlace("LOCKED_NAME_SENTINEL", "https://img/locked-sentinel.jpg", "PUBLIC", null);
            long media = jdbc.queryForObject("""
                    INSERT INTO media_files (user_id, storage_key) VALUES (?, 'locked-storage-sentinel') RETURNING id
                    """, Long.class, owner);
            jdbc.update("UPDATE collections SET cover_media_id = ? WHERE id = ?", media, c.id());
            jdbc.update("""
                    UPDATE places SET address = 'LOCKED_ADDRESS_SENTINEL', phone = 'LOCKED_PHONE_SENTINEL',
                                      description = 'LOCKED_DESCRIPTION_SENTINEL', image_media_id = ?,
                                      location = ST_SetSRID(ST_MakePoint(128.87654321, 38.12345678), 4326)::geography
                     WHERE id = ?
                    """, media, locked);
            addPlace(c.id(), owner, first, 0);
            addPlace(c.id(), owner, second, 1);
            addPlace(c.id(), owner, locked, 2);

            String body = detail(viewer, c.publicId()).andExpect(status().isOk())
                    .andExpect(jsonPath("$.coverImageUrl").value(nullValue()))
                    .andExpect(jsonPath("$.lockedPlaceCount").value(1)).andReturn().getResponse().getContentAsString();
            assertThat(body).doesNotContain(placePublicId(locked), "LOCKED_NAME_SENTINEL", "LOCKED_ADDRESS_SENTINEL",
                    "LOCKED_PHONE_SENTINEL", "LOCKED_DESCRIPTION_SENTINEL", "128.87654321", "38.12345678",
                    "locked-sentinel.jpg", "locked-storage-sentinel", "imageMediaId", "sourceCollectionId");
            detail(owner, c.publicId()).andExpect(jsonPath("$.places", hasSize(3)))
                    .andExpect(jsonPath("$.coverImageUrl").value("https://img/locked-sentinel.jpg"));

            String publicPlace = mvc.perform(get("/api/v1/places/" + placePublicId(locked)).servletPath("/api/v1")
                            .with(authentication(member(viewer))))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(publicPlace).contains("LOCKED_NAME_SENTINEL").doesNotContain(c.publicId());

            String username = jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, owner);
            mvc.perform(get("/api/v1/users/" + username + "/collections").servletPath("/api/v1")
                            .with(authentication(member(viewer))))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].coverImageUrl").value(nullValue()));

            jdbc.update("UPDATE places SET image_url = 'https://img/second.jpg' WHERE id = ?", second);
            detail(viewer, c.publicId()).andExpect(jsonPath("$.coverImageUrl").value("https://img/second.jpg"));
            jdbc.update("UPDATE places SET image_url = 'https://img/first.jpg' WHERE id = ?", first);
            detail(viewer, c.publicId()).andExpect(jsonPath("$.coverImageUrl").value("https://img/first.jpg"));
            jdbc.update("UPDATE collection_places SET sort_order = -1 WHERE collection_id = ? AND place_id = ?",
                    c.id(), locked);
            detail(null, c.publicId()).andExpect(jsonPath("$.places[0].id").value(placePublicId(locked)))
                    .andExpect(jsonPath("$.coverImageUrl").value("https://img/locked-sentinel.jpg"));
        }

        @Test
        @DisplayName("장소: 삭제된 장소는 빼고, 남이 직접 추가한 비공개 장소는 소유자에게만 보인다 (#283 표지 기준)")
        void placeFilters() throws Exception {
            Ref c = insertCollection(owner, "필터", "PUBLIC");
            long deletedPlace = insertPlace("삭제된 곳", null, "PUBLIC", null);
            jdbc.update("UPDATE places SET deleted_at = now() WHERE id = ?", deletedPlace);
            addPlace(c.id(), owner, deletedPlace, 0);
            addPlace(c.id(), owner, insertPlace("내가 추가한 곳", "https://img/private.jpg", "PRIVATE", owner), 1);
            addPlace(c.id(), owner, insertPlace("공개 장소", "https://img/public.jpg", "PUBLIC", null), 2);

            detail(viewer, c.publicId())
                    .andExpect(jsonPath("$.places[*].name", contains("공개 장소")))
                    .andExpect(jsonPath("$.coverImageUrl").value("https://img/public.jpg"));
            detail(owner, c.publicId())
                    .andExpect(jsonPath("$.places[*].name", contains("내가 추가한 곳", "공개 장소")))
                    .andExpect(jsonPath("$.places[0].isCustom").value(true))
                    .andExpect(jsonPath("$.coverImageUrl").value("https://img/private.jpg"));
        }

        @Test
        @DisplayName("savedByMe: 보는 사람이 저장한 장소만 true")
        void savedByViewer() throws Exception {
            Ref c = insertCollection(owner, "찜", "PUBLIC");
            long savedOne = insertPlace("찜한 곳", null, "PUBLIC", null);
            addPlace(c.id(), owner, savedOne, 0);
            addPlace(c.id(), owner, insertPlace("안 찜한 곳", null, "PUBLIC", null), 1);
            jdbc.update("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH')", viewer, savedOne);

            detail(viewer, c.publicId())
                    .andExpect(jsonPath("$.places[0].savedByMe").value(true))
                    .andExpect(jsonPath("$.places[1].savedByMe").value(false));
        }

        @Test
        @DisplayName("소유자가 정상 회원이 아니거나 id 형식이 틀리면 404")
        void inactiveOwnerAndMalformedId() throws Exception {
            Ref c = insertCollection(owner, "정지", "PUBLIC");
            jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", owner);

            detail(viewer, c.publicId()).andExpect(status().isNotFound());
            detail(viewer, "not-a-uuid")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
        }
    }

    // ── PUT ─────────────────────────────────────────────

    @Nested
    @DisplayName("수정")
    class Update {

        @Test
        @DisplayName("보낸 항목을 모두 바꾸고 200 CollectionDto, DB에도 반영 (isListed · pinIcon 포함)")
        void updatesAll() throws Exception {
            Ref c = insertCollection(owner, "성수 카페", "PRIVATE");

            update(owner, c.publicId(), """
                    {"isListed":false,"title":"  제주 노을  ","description":"바다","visibility":"PUBLIC",
                     "pinColor":"BROWN","pinIcon":"sunset","price":null,"removePlaceIds":[]}
                    """)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.id").value(c.publicId()))
                    .andExpect(jsonPath("$.title").value("제주 노을"))
                    .andExpect(jsonPath("$.description").value("바다"))
                    .andExpect(jsonPath("$.visibility").value("PUBLIC"))
                    .andExpect(jsonPath("$.pinColor").value("BROWN"))
                    .andExpect(jsonPath("$.pinIcon").value("sunset"))
                    .andExpect(jsonPath("$.isListed").value(false))
                    .andExpect(jsonPath("$.isMine").value(true));

            Map<String, Object> row = jdbc.queryForMap(
                    "SELECT title, description, visibility, pin_color, pin_icon, is_listed, updated_at > created_at AS touched FROM collections WHERE id = ?",
                    c.id());
            assertThat(row).containsEntry("title", "제주 노을")
                    .containsEntry("description", "바다")
                    .containsEntry("visibility", "PUBLIC")
                    .containsEntry("pin_color", "BROWN")
                    .containsEntry("pin_icon", "sunset")
                    .containsEntry("is_listed", false)
                    .containsEntry("touched", true);
        }

        @Test
        @DisplayName("장소 빼기: 담긴 행만 지우고 장소 수 · 표지 · 상세가 바로 맞음, 저장 장소와 다른 컬렉션은 그대로")
        void removesPlaces() throws Exception {
            Ref c = insertCollection(owner, "성수 카페", "PRIVATE");
            Ref other = insertCollection(owner, "다른 컬렉션", "PRIVATE");
            long first = insertPlace("첫 번째", "https://img/1.jpg", "PUBLIC", null);
            long second = insertPlace("두 번째", "https://img/2.jpg", "PUBLIC", null);
            long third = insertPlace("세 번째", null, "PUBLIC", null);
            addPlace(c.id(), owner, first, 0);
            addPlace(c.id(), owner, second, 1);
            addPlace(c.id(), owner, third, 2);
            addSavedPlace(other.id(), owner, first, 0);
            String firstId = placePublicId(first);
            String notInCollection = placePublicId(insertPlace("안 담은 곳", null, "PUBLIC", null));

            // 제목도 함께 바꿔, 컬렉션 저장(JPA)이 SQL로 줄인 place_count를 덮지 않는지 확인
            update(owner, c.publicId(), "{\"title\":\"새 이름\",\"removePlaceIds\":[\"%s\",\"%s\",\"%s\",\"bad\"]}"
                    .formatted(firstId, firstId, notInCollection))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("새 이름"))
                    .andExpect(jsonPath("$.placeCount").value(2))
                    .andExpect(jsonPath("$.coverImageUrl").value("https://img/2.jpg"));

            assertThat(jdbc.queryForObject("SELECT place_count FROM collections WHERE id = ?", Integer.class, c.id()))
                    .isEqualTo(2);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_places WHERE collection_id = ?", Integer.class, c.id()))
                    .isEqualTo(2);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM saved_places WHERE user_id = ? AND place_id = ?", Integer.class, owner, first))
                    .isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT place_count FROM collections WHERE id = ?", Integer.class, other.id()))
                    .isEqualTo(1);
            detail(owner, c.publicId())
                    .andExpect(jsonPath("$.places[*].name", contains("두 번째", "세 번째")));
            detail(owner, other.publicId())
                    .andExpect(jsonPath("$.places[*].name", contains("첫 번째")));

            // 이미 빠진 장소를 다시 보내도 200, 장소 수는 그대로
            update(owner, c.publicId(), "{\"removePlaceIds\":[\"%s\"]}".formatted(firstId))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.placeCount").value(2));
        }

        @Test
        @DisplayName("장소 빼기: 입력 오류 · 남의 것 · 숨김이면 장소도 빠지지 않음")
        void keepsPlacesWhenRejected() throws Exception {
            Ref c = insertCollection(owner, "공개", "PUBLIC");
            // 숨김은 요청 전에 정함 (테스트 전체가 한 트랜잭션이라, 읽은 뒤 SQL로 바꾸면 JPA 캐시가 옛 값을 돌려줌)
            Ref hidden = insertCollection(owner, "숨김", "PUBLIC");
            jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden.id());
            long place = insertPlace("장소", null, "PUBLIC", null);
            addPlace(c.id(), owner, place, 0);
            addSavedPlace(hidden.id(), owner, place, 0);
            String body = "{\"title\":\"%s\",\"removePlaceIds\":[\"%s\"]}";

            update(owner, c.publicId(), body.formatted("  ", placePublicId(place)))
                    .andExpect(jsonPath("$.code").value("NO_TITLE"));
            update(viewer, c.publicId(), body.formatted("남의 것", placePublicId(place)))
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_OWNER"));
            update(owner, hidden.publicId(), body.formatted("숨김", placePublicId(place)))
                    .andExpect(jsonPath("$.code").value("COLLECTION_HIDDEN"));

            for (Ref ref : List.of(c, hidden)) {
                assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_places WHERE collection_id = ?", Integer.class, ref.id()))
                        .isEqualTo(1);
                assertThat(jdbc.queryForObject("SELECT place_count FROM collections WHERE id = ?", Integer.class, ref.id()))
                        .isEqualTo(1);
            }
        }

        @Test
        @DisplayName("보내지 않은 항목은 그대로, 빈 설명 · 아이콘은 지움")
        void keepsMissingFields() throws Exception {
            Ref c = insertCollection(owner, "성수 카페", "FOLLOWERS");
            jdbc.update("UPDATE collections SET description = '조용한 곳', pin_icon = 'coffee', pin_color = 'LIME', is_listed = FALSE WHERE id = ?", c.id());

            update(owner, c.publicId(), "{\"title\":\"새 이름\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("새 이름"))
                    .andExpect(jsonPath("$.description").value("조용한 곳"))
                    .andExpect(jsonPath("$.visibility").value("FOLLOWERS"))
                    .andExpect(jsonPath("$.pinColor").value("LIME"))
                    .andExpect(jsonPath("$.pinIcon").value("coffee"))
                    .andExpect(jsonPath("$.isListed").value(false));

            update(owner, c.publicId(), "{\"description\":\"\",\"pinIcon\":\"  \"}")
                    .andExpect(jsonPath("$.description").value(nullValue()))
                    .andExpect(jsonPath("$.pinIcon").value(nullValue()));
        }

        @ParameterizedTest(name = "{1}")
        @CsvSource(delimiter = '|', value = {
                "{\"title\":\"  \"}                                | NO_TITLE",
                "{\"title\":\"0123456789012345678901234567890\"}   | TITLE_TOO_LONG",
                "{\"pinIcon\":\"0123456789012345678901234567890\"} | PIN_ICON_TOO_LONG",
                "{\"visibility\":\"FRIENDS\"}                      | INVALID_VISIBILITY",
                "{\"pinColor\":\"RED\"}                            | INVALID_PIN_COLOR",
                "{\"price\":550}                                  | INVALID_COLLECTION_PRICE",
        })
        @DisplayName("잘못된 입력은 400과 코드, 바뀌지 않음")
        void rejects(String body, String code) throws Exception {
            Ref c = insertCollection(owner, "그대로", "PRIVATE");

            update(owner, c.publicId(), body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value(code));
            assertThat(jdbc.queryForObject("SELECT title FROM collections WHERE id = ?", String.class, c.id()))
                    .isEqualTo("그대로");
        }

        @Test
        @DisplayName("남의 것: 볼 수 있으면 403, 볼 수 없으면 404, 숨김이면 소유자도 400")
        void ownershipAndHidden() throws Exception {
            Ref visible = insertCollection(owner, "공개", "PUBLIC");
            Ref invisible = insertCollection(owner, "비공개", "PRIVATE");
            Ref hidden = insertCollection(owner, "숨김", "PUBLIC");
            jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", hidden.id());

            update(viewer, visible.publicId(), "{\"title\":\"a\"}")
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_OWNER"));
            update(viewer, invisible.publicId(), "{\"title\":\"a\"}")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
            update(owner, hidden.publicId(), "{\"title\":\"a\"}")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("COLLECTION_HIDDEN"));
        }

        @Test
        @DisplayName("소유자가 정상 회원이 아니면 남의 수정 · 삭제는 상세처럼 404, 바뀌지 않음")
        void inactiveOwnerIsNotFound() throws Exception {
            Ref c = insertCollection(owner, "정지", "PUBLIC");
            jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", owner);

            update(viewer, c.publicId(), "{\"title\":\"a\"}")
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
            remove(viewer, c.publicId())
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
            assertThat(jdbc.queryForObject("SELECT title FROM collections WHERE id = ?", String.class, c.id()))
                    .isEqualTo("정지");
            assertThat(jdbc.queryForObject("SELECT deleted_at IS NULL FROM collections WHERE id = ?", Boolean.class, c.id()))
                    .isTrue();
        }

        @Test
        @DisplayName("로그인하지 않으면 401, CSRF 헤더가 없으면 403")
        void requiresLoginAndCsrf() throws Exception {
            Ref c = insertCollection(owner, "공개", "PUBLIC");

            mvc.perform(put("/api/v1/collections/" + c.publicId()).servletPath("/api/v1").with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"a\"}"))
                    .andExpect(status().isUnauthorized());
            mvc.perform(put("/api/v1/collections/" + c.publicId()).servletPath("/api/v1").with(authentication(member(owner)))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"a\"}"))
                    .andExpect(status().isForbidden());
        }
    }

    // ── DELETE ──────────────────────────────────────────

    @Nested
    @DisplayName("삭제")
    class Delete {

        @Test
        @DisplayName("204 소프트 삭제: 담긴 장소 · 저장 장소는 남고, 상세 · 목록에서 사라지며, 다시 지우면 404")
        void softDeletes() throws Exception {
            Ref c = insertCollection(owner, "지울 것", "PUBLIC");
            long place = insertPlace("장소", null, "PUBLIC", null);
            addPlace(c.id(), owner, place, 0);

            remove(owner, c.publicId()).andExpect(status().isNoContent());

            assertThat(jdbc.queryForObject("SELECT deleted_at IS NOT NULL FROM collections WHERE id = ?", Boolean.class, c.id()))
                    .isTrue();
            assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_places WHERE collection_id = ?", Integer.class, c.id()))
                    .isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM saved_places WHERE user_id = ? AND place_id = ?", Integer.class, owner, place))
                    .isEqualTo(1);
            detail(owner, c.publicId()).andExpect(status().isNotFound());
            mvc.perform(get("/api/v1/collections").servletPath("/api/v1").with(authentication(member(owner))))
                    .andExpect(jsonPath("$", hasSize(0)));
            remove(owner, c.publicId())
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("COLLECTION_NOT_FOUND"));
        }

        @Test
        @DisplayName("숨긴 컬렉션도 소유자는 지울 수 있다")
        void deletesHidden() throws Exception {
            Ref c = insertCollection(owner, "숨김", "PUBLIC");
            jdbc.update("UPDATE collections SET hidden_at = now() WHERE id = ?", c.id());

            remove(owner, c.publicId()).andExpect(status().isNoContent());
        }

        @Test
        @DisplayName("남의 것: 볼 수 있으면 403, 볼 수 없으면 404, 비로그인 401 — 모두 지워지지 않음")
        void othersCannotDelete() throws Exception {
            Ref visible = insertCollection(owner, "공개", "PUBLIC");
            Ref invisible = insertCollection(owner, "비공개", "PRIVATE");

            remove(viewer, visible.publicId()).andExpect(status().isForbidden());
            remove(viewer, invisible.publicId()).andExpect(status().isNotFound());
            mvc.perform(delete("/api/v1/collections/" + visible.publicId()).servletPath("/api/v1").with(csrf()))
                    .andExpect(status().isUnauthorized());

            assertThat(jdbc.queryForObject("SELECT count(*) FROM collections WHERE owner_id = ? AND deleted_at IS NULL",
                    Integer.class, owner)).isEqualTo(2);
        }
    }

    @Test
    @DisplayName("구매 가능 여부는 현재 사용자 기준이고 상세 조회는 데이터를 바꾸지 않는다")
    void canPurchaseFollowsTheViewerWithoutWriting() throws Exception {
        Ref c = insertCollection(owner, "판매", "PUBLIC");
        jdbc.update("UPDATE collections SET price = 500, sale_enabled = TRUE WHERE id = ?", c.id());
        for (int i = 0; i < 3; i++) {
            addPlace(c.id(), owner, insertPlace("판매장소" + i, null, "PUBLIC", null), i);
        }
        long gradeId = approveOwner();

        var updatedAt = jdbc.queryForObject("SELECT updated_at FROM collections WHERE id = ?", java.time.OffsetDateTime.class, c.id());
        int purchases = jdbc.queryForObject("SELECT count(*) FROM collection_purchases", Integer.class);
        int payments = jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class);

        detail(viewer, c.publicId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.saleStatus").value("ON_SALE"))
                .andExpect(jsonPath("$.canPurchase").value(true));
        assertThat(jdbc.queryForObject("SELECT updated_at FROM collections WHERE id = ?", java.time.OffsetDateTime.class, c.id()))
                .isEqualTo(updatedAt);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM collection_purchases", Integer.class)).isEqualTo(purchases);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class)).isEqualTo(payments);

        detail(owner, c.publicId()).andExpect(jsonPath("$.canPurchase").value(false)).andExpect(jsonPath("$.isMine").value(true));
        mvc.perform(get("/api/v1/collections/" + c.publicId()).servletPath("/api/v1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.canPurchase").value(false));

        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", viewer);
        entities.clear();
        detail(viewer, c.publicId()).andExpect(jsonPath("$.canPurchase").value(false));
        jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", viewer);
        entities.clear();

        jdbc.update("UPDATE creators SET grade_id = NULL WHERE user_id = ?", owner);
        entities.clear();
        detail(viewer, c.publicId()).andExpect(jsonPath("$.canPurchase").value(false));
        jdbc.update("UPDATE creators SET grade_id = ? WHERE user_id = ?", gradeId, owner);
        entities.clear();

        jdbc.update("UPDATE creators SET status = 'SUSPENDED' WHERE user_id = ?", owner);
        entities.clear();
        detail(viewer, c.publicId()).andExpect(jsonPath("$.saleStatus").value("PAUSED"))
                .andExpect(jsonPath("$.canPurchase").value(false));
        jdbc.update("UPDATE creators SET status = 'APPROVED' WHERE user_id = ?", owner);
        entities.clear();

        jdbc.update("UPDATE collections SET sale_enabled = FALSE WHERE id = ?", c.id());
        entities.clear();
        detail(viewer, c.publicId()).andExpect(jsonPath("$.saleStatus").value("PAUSED"))
                .andExpect(jsonPath("$.canPurchase").value(false));
        jdbc.update("UPDATE collections SET sale_enabled = TRUE WHERE id = ?", c.id());
        entities.clear();

        long versionId = jdbc.queryForObject("""
                INSERT INTO collection_versions (
                    collection_id, version_no, title, place_count, pin_color, fingerprint_version, content_fingerprint
                ) VALUES (?, 1, '판매', 3, 'GREEN', 1, decode(repeat('ab', 32), 'hex')) RETURNING id
                """, Long.class, c.id());
        long paymentId = jdbc.queryForObject("""
                INSERT INTO payments (order_id, user_id, purpose, target_id, amount, status, created_at, updated_at)
                VALUES (?, ?, 'COLLECTION', ?, 500, 'APPROVED', now(), now()) RETURNING id
                """, Long.class, "order-" + UUID.randomUUID(), viewer, c.id());
        jdbc.update("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount, status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 500, 0.10, 50, 'ACTIVE', now(), now())
                """, c.id(), viewer, owner, paymentId, versionId);
        entities.clear();
        detail(viewer, c.publicId()).andExpect(jsonPath("$.isPurchased").value(true))
                .andExpect(jsonPath("$.saleStatus").value("ON_SALE"))
                .andExpect(jsonPath("$.canPurchase").value(false));

        Ref hidden = insertCollection(owner, "비공개", "PRIVATE");
        detail(owner, hidden.publicId()).andExpect(status().isOk()).andExpect(jsonPath("$.canPurchase").value(false));
        detail(viewer, hidden.publicId()).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("구매를 유지한 사람만 별점을 남기고, 환불하면 그 점수와 판매 수에서 빠진다")
    void activeBuyerRatesAndRefundRemovesIt() throws Exception {
        Ref c = insertCollection(owner, "별점", "PUBLIC");
        jdbc.update("UPDATE collections SET price = 500 WHERE id = ?", c.id());
        long versionId = jdbc.queryForObject("""
                INSERT INTO collection_versions (
                    collection_id, version_no, title, place_count, pin_color, fingerprint_version, content_fingerprint
                ) VALUES (?, 1, '별점', 0, 'GREEN', 1, decode(repeat('ab', 32), 'hex')) RETURNING id
                """, Long.class, c.id());
        long paymentId = jdbc.queryForObject("""
                INSERT INTO payments (order_id, user_id, purpose, target_id, amount, status, created_at, updated_at)
                VALUES (?, ?, 'COLLECTION', ?, 500, 'APPROVED', now(), now()) RETURNING id
                """, Long.class, "order-" + UUID.randomUUID(), viewer, c.id());
        jdbc.update("""
                INSERT INTO collection_purchases (
                    collection_id, user_id, seller_id, payment_id, collection_version_id, amount, fee_rate, fee_amount, status, created_at, updated_at
                ) VALUES (?, ?, ?, ?, ?, 500, 0.10, 50, 'ACTIVE', now(), now())
                """, c.id(), viewer, owner, paymentId, versionId);
        entities.clear();

        detail(viewer, c.publicId()).andExpect(status().isOk())
                .andExpect(jsonPath("$.salesCount").value(1))
                .andExpect(jsonPath("$.ratingCount").value(0))
                .andExpect(jsonPath("$.ratingAverage").value(nullValue()))
                .andExpect(jsonPath("$.myRating").value(nullValue()));
        rate(owner, c.publicId(), "{\"score\":5}").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RATING_REQUIRES_PURCHASE"));
        rate(viewer, c.publicId(), "{\"score\":4.5}").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_RATING"));
        rate(viewer, c.publicId(), "{\"score\":4}").andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(4))
                .andExpect(jsonPath("$.ratingCount").value(1))
                .andExpect(jsonPath("$.salesCount").value(1));
        detail(viewer, c.publicId()).andExpect(jsonPath("$.myRating").value(4))
                .andExpect(jsonPath("$.ratingAverage").value(4.0));
        rate(viewer, c.publicId(), "{\"score\":2}").andExpect(status().isOk())
                .andExpect(jsonPath("$.score").value(2));
        detail(viewer, c.publicId()).andExpect(jsonPath("$.myRating").value(2))
                .andExpect(jsonPath("$.ratingCount").value(1));

        grants.refundByPayment(paymentId);
        entities.clear();
        detail(viewer, c.publicId()).andExpect(jsonPath("$.isPurchased").value(false))
                .andExpect(jsonPath("$.salesCount").value(0))
                .andExpect(jsonPath("$.ratingCount").value(0))
                .andExpect(jsonPath("$.ratingAverage").value(nullValue()))
                .andExpect(jsonPath("$.myRating").value(nullValue()));
        rate(viewer, c.publicId(), "{\"score\":3}").andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("RATING_REQUIRES_PURCHASE"));
    }

    @Test
    @DisplayName("공개는 GET /collections/{id} 한 단계만: 내 목록 · 하위 경로는 비로그인 401")
    void onlyDetailIsPublic() throws Exception {
        Ref c = insertCollection(owner, "공개", "PUBLIC");

        mvc.perform(get("/api/v1/collections").servletPath("/api/v1")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/collections/" + c.publicId() + "/versions").servletPath("/api/v1"))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/collections/" + c.publicId() + "/versions").servletPath("/api/v1")
                        .with(authentication(member(owner))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    // ── helpers ─────────────────────────────────────────

    private record Ref(long id, String publicId) {
    }

    private ResultActions detail(Long userId, String publicId) throws Exception {
        var request = get("/api/v1/collections/" + publicId).servletPath("/api/v1");
        return mvc.perform(userId == null ? request : request.with(authentication(member(userId))));
    }

    private ResultActions rate(long userId, String publicId, String body) throws Exception {
        return mvc.perform(put("/api/v1/collections/" + publicId + "/rating").servletPath("/api/v1")
                .with(csrf()).with(authentication(member(userId)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions update(long userId, String publicId, String body) throws Exception {
        return mvc.perform(put("/api/v1/collections/" + publicId).servletPath("/api/v1")
                .with(csrf()).with(authentication(member(userId)))
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions remove(long userId, String publicId) throws Exception {
        return mvc.perform(delete("/api/v1/collections/" + publicId).servletPath("/api/v1")
                .with(csrf()).with(authentication(member(userId))));
    }

    private static String randomUsername() {
        return "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private long approveOwner() {
        long application = jdbc.queryForObject("""
                INSERT INTO creator_applications (user_id, category, intro, plan)
                VALUES (?, 'CAFE', '소개', '계획') RETURNING id
                """, Long.class, owner);
        long admin = jdbc.queryForObject("""
                INSERT INTO admins (username, password_hash, role, status)
                VALUES (?, 'fixture', 'OPERATOR', 'ACTIVE') RETURNING id
                """, Long.class, randomUsername());
        jdbc.update("""
                UPDATE creator_applications SET status = 'APPROVED', reviewer_admin_id = ?, reviewed_at = now()
                 WHERE id = ?
                """, admin, application);
        long grade = jdbc.queryForObject("""
                INSERT INTO creator_grades (name, fee_rate) VALUES (?, 0.10) RETURNING id
                """, Long.class, randomUsername());
        jdbc.update("""
                INSERT INTO creators (user_id, approved_application_id, grade_id, status, approved_at)
                VALUES (?, ?, ?, 'APPROVED', now())
                """, owner, application, grade);
        return grade;
    }

    private long insertUser(String username, String displayName) {
        long id = jdbc.queryForObject("INSERT INTO users (username, email, display_name) VALUES (?, ?, ?) RETURNING id",
                Long.class, username, username + "@example.com", displayName);
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둡니다.
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private Ref insertCollection(long ownerId, String title, String visibility) {
        return jdbc.queryForObject("""
                INSERT INTO collections (owner_id, title, visibility, created_at, updated_at)
                VALUES (?, ?, ?, now() - interval '1 day', now() - interval '1 day')
                RETURNING id, CAST(public_id AS TEXT) AS public_id
                """, (rs, n) -> new Ref(rs.getLong("id"), rs.getString("public_id")), ownerId, title, visibility);
    }

    private long insertPlace(String name, String imageUrl, String visibility, Long ownerId) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, owner_id, image_url)
                VALUES (?, ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', ?, ?, ?)
                RETURNING id
                """, Long.class, ownerId == null ? "SYSTEM" : "CUSTOM", name, visibility, ownerId, imageUrl);
    }

    private String placePublicId(long placeId) {
        return jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM places WHERE id = ?", String.class, placeId);
    }

    /** 컬렉션 장소는 소유자의 저장 장소에서 담습니다. */
    private void addPlace(long collectionId, long ownerId, long placeId, int sortOrder) {
        jdbc.update("INSERT INTO saved_places (user_id, place_id, source_type) VALUES (?, ?, 'SEARCH')", ownerId, placeId);
        addSavedPlace(collectionId, ownerId, placeId, sortOrder);
    }

    /** 이미 저장한 장소를 컬렉션에 하나 더 담습니다. */
    private void addSavedPlace(long collectionId, long ownerId, long placeId, int sortOrder) {
        long savedPlaceId = jdbc.queryForObject("SELECT id FROM saved_places WHERE user_id = ? AND place_id = ?",
                Long.class, ownerId, placeId);
        jdbc.update("INSERT INTO collection_places (collection_id, saved_place_id, place_id, sort_order) VALUES (?, ?, ?, ?)",
                collectionId, savedPlaceId, placeId, sortOrder);
        jdbc.update("UPDATE collections SET place_count = place_count + 1 WHERE id = ?", collectionId);
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
