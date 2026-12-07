package com.pickong.place.adapter.in.web.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.port.in.TokenUseCase;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.media.application.port.out.ObjectStoragePort;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.LockSupport;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(properties = "spring.datasource.hikari.pool-name=admin-place-mutation-tests")
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AdminPlaceMutationIntegrationTest {

    private static final String PATH = "/api/v1/admin/places";
    private static final String BASE = """
            {"name":"New place","address":"New address","category":"CAFE","lat":37.5665,"lng":126.978}
            """.strip();
    private static final String OLD_BBOX = "126.977,37.565,126.979,37.568";
    private static final String NEW_BBOX = "127.047,37.499,127.049,37.501";
    private static final String WEEKLY = """
            "businessHours":[{"dayOfWeek":6,"openTime":1439,"closeTime":2879,"closed":false},
                             {"dayOfWeek":2,"openTime":0,"closeTime":0,"closed":true},
                             {"dayOfWeek":0,"openTime":0,"closeTime":1440,"closed":false}]
            """.strip();
    private static final String EXCEPTIONS = """
            "hoursExceptions":[{"exceptionDate":"2026-12-26","openTime":1200,"closeTime":1515,"closed":false,"note":"　"},
                               {"exceptionDate":"2026-12-25","openTime":null,"closeTime":null,"closed":true,"note":" 휴무 "}]
            """.strip();
    private static final List<String> REFERENCE_TABLES = List.of("saved_places", "feed_places", "collection_places", "place_submissions");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired TokenUseCase tokens;
    @Autowired PlatformTransactionManager transactions;
    @MockitoBean ObjectStoragePort storage;

    @ParameterizedTest
    @ValueSource(strings = {"SUPER_ADMIN", "OPERATOR"})
    void patchMatchesDetailAndMovesTheSamePlaceBetweenMemberMapBounds(String role) throws Exception {
        long admin = admin(role, "ACTIVE");
        UUID id = place();
        Map<String, Object> before = row(id);
        long placeId = id(id);
        Cookie member = memberCookie(member());
        assertThat(map(member, OLD_BBOX, false).get("places").findValuesAsString("id")).contains(id.toString());
        assertThat(map(member, NEW_BBOX, false).get("places").findValuesAsString("id")).doesNotContain(id.toString());

        JsonNode response = json(write(admin, patchBody(id, """
                {"name":" New name ","address":" New address ","category":"SHOP","lat":37.5,"lng":127.048}
                """)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("New name"))
                .andExpect(jsonPath("$.address").value("New address"))
                .andExpect(jsonPath("$.category").value("SHOP"))
                .andExpect(jsonPath("$.sourceType").value("SYSTEM"))
                .andExpect(jsonPath("$.visibility").value("PUBLIC")));
        assertThat(json(detail(admin, id).andExpect(status().isOk()))).isEqualTo(response);
        assertThat(json(list(admin)).findValuesAsString("name")).contains("New name");
        assertThat(row(id)).containsEntry("id", placeId).containsEntry("created_at", before.get("created_at"));
        assertThat(jdbc.queryForObject("SELECT updated_at > created_at FROM places WHERE public_id = ?", Boolean.class, id)).isTrue();
        assertThat(jdbc.queryForMap("""
                SELECT ST_X(location::geometry) AS lng, ST_Y(location::geometry) AS lat,
                       ST_SRID(location::geometry) AS srid FROM places WHERE public_id = ?
                """, id)).containsEntry("lng", 127.048d).containsEntry("lat", 37.5d).containsEntry("srid", 4326);
        assertThat(map(member, OLD_BBOX, false).get("places").findValuesAsString("id")).doesNotContain(id.toString());
        assertThat(map(member, NEW_BBOX, false).get("places").findValuesAsString("id")).contains(id.toString());
        assertThat(audit(id)).singleElement().satisfies(entry -> assertThat(entry)
                .containsEntry("admin_id", admin).containsEntry("target_id", placeId).containsEntry("target_type", "PLACE")
                .containsEntry("action_type", "UPDATE_PLACE").containsEntry("detail", "name,address,category,location")
                .containsEntry("reason", null).containsEntry("source_report_id", null));
    }

    @ParameterizedTest
    @CsvSource({"-90, -180", "90, 180", "0, 0"})
    void coordinateUpdatesAreIndependentAndAcceptBoundaries(double lat, double lng) throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID id = place();
        write(admin, patchBody(id, "{\"lat\":" + lat + "}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.lat").value(lat)).andExpect(jsonPath("$.lng").value(126.978));
        write(admin, patchBody(id, "{\"lng\":" + lng + "}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.lat").value(lat)).andExpect(jsonPath("$.lng").value(lng));
        assertThat(row(id)).containsEntry("address", null);
    }

    @ParameterizedTest
    @MethodSource("invalidPatches")
    void invalidPatchesAreAtomic(String request) throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID id = place();
        var before = row(id);
        error(write(admin, patchBody(id, request)), 400, "INVALID_INPUT");
        assertThat(row(id)).isEqualTo(before);
        assertThat(audit(id)).isEmpty();
    }

    private static Stream<String> invalidPatches() {
        Stream<String> nullOrImmutable = Stream.of("name", "address", "category", "lat", "lng", "businessHours",
                "hoursExceptions", "id", "publicId", "placeId", "adminId", "userId", "sourceType", "visibility",
                "imageUrl", "imageMediaId", "deletedAt", "createdAt", "updatedAt", "unknown")
                .map(field -> "{\"" + field + "\":null}");
        return Stream.concat(nullOrImmutable, Stream.of("{}", "[1]", "{", "{\"name\":1}", "{\"address\":true}",
                "{\"name\":\"　 \"}", "{\"address\":\"\"}", "{\"category\":\"unknown\"}", "{\"lat\":\"37\"}",
                "{\"lng\":181}", "{\"lat\":-91}", "{\"lat\":1e999}", "{\"mediaId\":1}",
                "{\"mediaId\":\"01\"}", "{\"mediaId\":\"9223372036854775808\"}", "{\"businessHours\":[null]}",
                "{\"hoursExceptions\":[null]}", "{\"businessHours\":{}}", "{\"hoursExceptions\":true}",
                "{\"businessHours\":[{\"dayOfWeek\":0,\"openTime\":0,\"closeTime\":1,\"closed\":true}]}",
                "{\"businessHours\":[{\"dayOfWeek\":0,\"openTime\":1439,\"closeTime\":2880,\"closed\":false}]}",
                "{\"businessHours\":[{\"dayOfWeek\":0,\"openTime\":0,\"closeTime\":0,\"closed\":true},{\"dayOfWeek\":0,\"openTime\":0,\"closeTime\":1440,\"closed\":false}]}",
                "{\"hoursExceptions\":[{\"exceptionDate\":\"2026-02-29\",\"closed\":true}]}",
                "{\"hoursExceptions\":[{\"exceptionDate\":\"2026-12-25\",\"closed\":true,\"openTime\":0}]}",
                "{\"hoursExceptions\":[{\"exceptionDate\":\"2026-12-25\",\"closed\":false,\"openTime\":null,\"closeTime\":30}]}",
                "{\"hoursExceptions\":[{\"exceptionDate\":\"2026-12-25\",\"closed\":true},{\"exceptionDate\":\"2026-12-25\",\"closed\":true}]}"));
    }

    @Test
    void replacesAndClearsOnlyProvidedSchedulesAndTreatsReorderedEqualRowsAsNoOp() throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID id = place();
        UUID other = place();
        seedHours(id);
        seedHours(other);
        var otherBefore = schedules(other);
        var before = schedules(id);
        write(admin, patchBody(id, "{\"name\":\"New name\"}")).andExpect(status().isOk());
        assertThat(schedules(id)).isEqualTo(before);

        write(admin, patchBody(id, "{" + WEEKLY + "," + EXCEPTIONS + "}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.businessHours[*].dayOfWeek").value(contains(0, 2, 6)))
                .andExpect(jsonPath("$.businessHours[*].closeTime").value(contains(1440, 0, 2879)))
                .andExpect(jsonPath("$.hoursExceptions[*].exceptionDate").value(contains("2026-12-25", "2026-12-26")))
                .andExpect(jsonPath("$.hoursExceptions[0].openTime").value(nullValue()))
                .andExpect(jsonPath("$.hoursExceptions[0].closeTime").value(nullValue()))
                .andExpect(jsonPath("$.hoursExceptions[0].note").value("휴무"))
                .andExpect(jsonPath("$.hoursExceptions[1].note").value(nullValue()));
        var updated = row(id);
        var schedules = schedules(id);
        write(admin, patchBody(id, "{" + EXCEPTIONS + "," + WEEKLY + "}")).andExpect(status().isOk());
        assertThat(row(id)).isEqualTo(updated);
        assertThat(schedules(id)).isEqualTo(schedules);
        assertThat(actions(id)).containsExactly("UPDATE_PLACE", "UPDATE_PLACE");

        write(admin, patchBody(id, "{\"businessHours\":[]}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.businessHours").isEmpty()).andExpect(jsonPath("$.hoursExceptions.length()").value(2));
        write(admin, patchBody(id, "{\"hoursExceptions\":[]}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.businessHours").isEmpty()).andExpect(jsonPath("$.hoursExceptions").isEmpty());
        assertThat(schedules(other)).isEqualTo(otherBefore);
    }

    @Test
    void keepsCrossOwnerAndLegacyPhotosAndCanAddReplaceRemoveAndReuseOwnedMedia() throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        long otherAdmin = admin("SUPER_ADMIN", "ACTIVE");
        long old = image(otherAdmin, "UPLOADED");
        long fresh = image(admin, "UPLOADED");
        UUID id = place();
        write(otherAdmin, patchBody(id, imageBody(old))).andExpect(status().isOk());
        write(admin, patchBody(id, "{\"name\":\"Keep photo\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(url(old)));
        error(write(admin, patchBody(id, imageBody(old))), 404, "MEDIA_NOT_FOUND");
        write(admin, patchBody(id, imageBody(fresh))).andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(url(fresh)));
        assertThat(row(id)).containsEntry("image_media_id", fresh).containsEntry("image_url", url(fresh));
        assertThat(json(list(admin)).findValuesAsString("imageUrl")).contains(url(fresh));
        detail(admin, id).andExpect(jsonPath("$.imageUrl").value(url(fresh)));
        var updated = row(id);
        write(admin, patchBody(id, imageBody(fresh))).andExpect(status().isOk());
        assertThat(row(id)).isEqualTo(updated);

        write(otherAdmin, patchBody(id, "{\"mediaId\":null}")).andExpect(status().isOk());
        assertThat(row(id)).containsEntry("image_media_id", null).containsEntry("image_url", null);
        var removed = row(id);
        write(admin, patchBody(id, "{\"mediaId\":null}")).andExpect(status().isOk());
        assertThat(row(id)).isEqualTo(removed);
        assertThat(actions(id)).containsExactly("UPDATE_PLACE", "UPDATE_PLACE", "UPDATE_PLACE", "UPDATE_PLACE");
        assertThat(audit(id).getLast()).containsEntry("detail", "photo:removed");
        assertThat(audit(id).get(2)).containsEntry("detail", "photo:replaced");
        write(admin, patchBody(place(), imageBody(fresh))).andExpect(status().isOk());
        write(otherAdmin, patchBody(place(), imageBody(old))).andExpect(status().isOk());
        assertThat(media(old)).containsEntry("admin_id", otherAdmin).containsEntry("status", "UPLOADED");
        assertThat(media(fresh)).containsEntry("admin_id", admin).containsEntry("status", "UPLOADED");

        UUID legacy = place();
        String legacyUrl = "https://example.invalid/legacy";
        jdbc.update("UPDATE places SET image_url = ? WHERE public_id = ?", legacyUrl, legacy);
        write(admin, patchBody(legacy, "{\"name\":\"Keep legacy\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.imageUrl").value(legacyUrl));
        write(admin, patchBody(legacy, "{\"mediaId\":null}")).andExpect(status().isOk());
        assertThat(row(legacy)).containsEntry("image_media_id", null).containsEntry("image_url", null);
        verifyNoInteractions(storage);
    }

    @Test
    void resendingACurrentPhotoStillRejectsAReferenceFromAnotherPlace() throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        long photo = image(admin, "UPLOADED");
        UUID id = place();
        write(admin, patchBody(id, imageBody(photo))).andExpect(status().isOk());
        // Simulate a legacy duplicate reference outside the admin write flow.
        jdbc.update("UPDATE places SET image_media_id = ? WHERE public_id = ?", photo, place());
        error(write(admin, patchBody(id, imageBody(photo))), 409, "PLACE_IMAGE_ALREADY_LINKED");
        assertThat(actions(id)).containsExactly("UPDATE_PLACE");
        verifyNoInteractions(storage);
    }

    @Test
    void rejectsForeignPendingFailedAndOccupiedPhotosIncludingSoftDeletedPlaces() throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID destination = place();
        UUID source = place();
        var before = row(destination);
        long occupied = image(admin, "UPLOADED");
        write(admin, patchBody(source, imageBody(occupied))).andExpect(status().isOk());
        long memberImage = jdbc.queryForObject("INSERT INTO media_files(user_id) VALUES (?) RETURNING id", Long.class, member());
        long foreign = image(admin("OPERATOR", "ACTIVE"), "UPLOADED");
        for (long unavailable : List.of(memberImage, foreign, Long.MAX_VALUE)) {
            error(write(admin, patchBody(destination, imageBody(unavailable))), 404, "MEDIA_NOT_FOUND");
        }
        error(write(admin, patchBody(destination, imageBody(image(admin, "PENDING")))), 400, "MEDIA_NOT_UPLOADED");
        error(write(admin, patchBody(destination, imageBody(image(admin, "FAILED")))), 409, "MEDIA_UPLOAD_FAILED");
        error(write(admin, patchBody(destination, imageBody(occupied))), 409, "PLACE_IMAGE_ALREADY_LINKED");
        write(admin, deleteRequest(source)).andExpect(status().isNoContent());
        error(write(admin, patchBody(destination, imageBody(occupied))), 409, "PLACE_IMAGE_ALREADY_LINKED");
        assertThat(row(destination)).isEqualTo(before);
        assertThat(audit(destination)).isEmpty();
        verifyNoInteractions(storage);
    }

    @ParameterizedTest
    @CsvSource({"CUSTOM,PUBLIC,false,409", "AI_EXTRACTED,PUBLIC,false,409", "OLD_IMPORT,PUBLIC,false,409",
            "SYSTEM,PRIVATE,false,404", "SYSTEM,PUBLIC,true,404"})
    void bothWritesRejectIneligiblePlaces(String source, String visibility, boolean deleted, int expected) throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID id = place(source, visibility, deleted, 37.5665, 126.978);
        var before = row(id);
        String code = expected == 404 ? "PLACE_NOT_FOUND" : "PLACE_NOT_MANAGEABLE";
        error(write(admin, patchBody(id, "{\"name\":\"New\"}")), expected, code);
        error(write(admin, deleteRequest(id)), expected, code);
        assertThat(row(id)).isEqualTo(before);
        assertThat(audit(id)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PATCH", "DELETE"})
    void securityUsesExistingRoleAccountStatusAndCsrfChecks(String method) throws Exception {
        UUID id = place();
        long operator = admin("OPERATOR", "ACTIVE");
        long inactive = admin("OPERATOR", "DISABLED");
        long cs = admin("STAFF", "ACTIVE");
        Cookie member = memberCookie(member());
        error(mvc.perform(request(method, id).with(authentication(principal(operator)))), 403, "INVALID_CSRF_TOKEN");
        error(mvc.perform(request(method, id).with(authentication(principal(operator))).with(csrf().useInvalidToken())),
                403, "INVALID_CSRF_TOKEN");
        error(mvc.perform(request(method, id)), 403, "INVALID_CSRF_TOKEN");
        error(mvc.perform(request(method, id).with(csrf())), 401, "UNAUTHORIZED");
        error(mvc.perform(request(method, id).with(csrf()).cookie(member)), 403, "FORBIDDEN");
        write(inactive, request(method, id)).andExpect(status().isUnauthorized());
        error(write(cs, request(method, id)), 403, "FORBIDDEN");
        error(write(operator, request(method, id(id))), 400, "INVALID_INPUT");
        error(write(operator, request(method, "1-1-1-1-1")), 400, "INVALID_INPUT");
        error(write(operator, request(method, UUID.randomUUID())), 404, "PLACE_NOT_FOUND");
        detail(cs, id).andExpect(status().isOk());
        assertThat(json(list(cs)).findValuesAsString("id")).contains(id.toString());
        assertThat(audit(id)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"SUPER_ADMIN", "OPERATOR"})
    void softDeletionPreservesReferencesPhotoHoursAndExistingCreateAudit(String role) throws Exception {
        long admin = admin(role, "ACTIVE");
        long photo = image(admin, "UPLOADED");
        UUID id = UUID.fromString(json(write(admin, createBody(photo)).andExpect(status().isCreated())).get("id").asString());
        long placeId = id(id);
        long member = member();
        seedReferences(admin, member, placeId);
        seedHours(id);
        UUID neighbor = place("SYSTEM", "PUBLIC", false, 37.5665, 126.978);
        var neighborBefore = row(neighbor);
        var before = row(id);
        var schedulesBefore = schedules(id);
        var referencesBefore = references(placeId);
        var mediaBefore = media(photo);
        Cookie cookie = memberCookie(member);
        int beforeCluster = nearbyCount(map(cookie, OLD_BBOX, true));
        assertThat(beforeCluster).isGreaterThanOrEqualTo(2);
        assertThat(map(cookie, OLD_BBOX, false).get("places").findValuesAsString("id")).contains(id.toString());

        write(admin, deleteRequest(id)).andExpect(status().isNoContent()).andExpect(content().string(""));
        var after = row(id);
        assertThat(after.get("deleted_at")).isNotNull().isEqualTo(after.get("updated_at"));
        after.remove("deleted_at");
        after.remove("updated_at");
        before.remove("deleted_at");
        before.remove("updated_at");
        assertThat(after).isEqualTo(before);
        assertThat(schedules(id)).isEqualTo(schedulesBefore);
        assertThat(references(placeId)).isEqualTo(referencesBefore);
        assertThat(media(photo)).isEqualTo(mediaBefore);
        assertThat(row(neighbor)).isEqualTo(neighborBefore);
        assertThat(json(list(admin)).findValuesAsString("id")).doesNotContain(id.toString());
        error(detail(admin, id), 404, "PLACE_NOT_FOUND");
        JsonNode bbox = map(cookie, OLD_BBOX, false);
        assertThat(bbox.get("places").findValuesAsString("id")).contains(neighbor.toString()).doesNotContain(id.toString());
        assertThat(nearbyCount(map(cookie, OLD_BBOX, true))).isEqualTo(beforeCluster - 1);
        var deleted = row(id);
        error(write(admin, deleteRequest(id)), 404, "PLACE_NOT_FOUND");
        error(write(admin, patchBody(id, "{\"name\":\"Restore?\"}")), 404, "PLACE_NOT_FOUND");
        assertThat(row(id)).isEqualTo(deleted);
        assertThat(actions(id)).containsExactly("CREATE_PLACE", "DELETE_PLACE");
        assertThat(audit(id).getLast()).containsEntry("admin_id", admin).containsEntry("target_id", placeId)
                .containsEntry("target_type", "PLACE").containsEntry("reason", null).containsEntry("detail", null);
        verifyNoInteractions(storage);
    }

    @ParameterizedTest
    @CsvSource({"places,name <> 'Reject patch'", "place_business_hours,day_of_week < 0",
            "place_hours_exceptions,place_id < 0", "admin_action_logs,action_type <> 'UPDATE_PLACE'"})
    void patchRollsBackEveryWriteAndAllowsRetryWithSamePhoto(String table, String predicate) throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID id = place();
        long old = image(admin, "UPLOADED");
        long fresh = image(admin, "UPLOADED");
        write(admin, patchBody(id, imageBody(old))).andExpect(status().isOk());
        seedHours(id);
        seedReferences(admin, member(), id(id));
        var before = row(id);
        var history = audit(id);
        var hours = schedules(id);
        var references = references(id(id));
        var oldMedia = media(old);
        var freshMedia = media(fresh);
        String body = "{\"name\":\"Reject patch\",\"address\":\"Changed\",\"category\":\"SHOP\",\"lng\":128,"
                + WEEKLY + "," + EXCEPTIONS + ",\"mediaId\":\"" + fresh + "\"}";

        withRejectedWrite(table, predicate, () -> {
            error(write(admin, patchBody(id, body)), 500, "INTERNAL_SERVER_ERROR");
            assertThat(row(id)).isEqualTo(before);
            assertThat(schedules(id)).isEqualTo(hours);
            assertThat(audit(id)).isEqualTo(history);
            assertThat(references(id(id))).isEqualTo(references);
            assertThat(media(old)).isEqualTo(oldMedia);
            assertThat(media(fresh)).isEqualTo(freshMedia);
            assertThat(jdbc.queryForObject("SELECT count(*) FROM places WHERE image_media_id = ?", Long.class, fresh)).isZero();
        });
        write(admin, patchBody(id, body)).andExpect(status().isOk()).andExpect(jsonPath("$.imageUrl").value(url(fresh)));
        verifyNoInteractions(storage);
    }

    @Test
    void deleteRollsBackWhenAuditFailsAndCanBeRetried() throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID id = place();
        long photo = image(admin, "UPLOADED");
        write(admin, patchBody(id, imageBody(photo))).andExpect(status().isOk());
        seedHours(id);
        long member = member();
        seedReferences(admin, member, id(id));
        Cookie cookie = memberCookie(member);
        var before = row(id);
        var hours = schedules(id);
        var references = references(id(id));
        var mediaBefore = media(photo);
        var history = audit(id);
        withRejectedWrite("admin_action_logs", "action_type <> 'DELETE_PLACE'", () -> {
            error(write(admin, deleteRequest(id)), 500, "INTERNAL_SERVER_ERROR");
            assertThat(row(id)).isEqualTo(before);
            assertThat(schedules(id)).isEqualTo(hours);
            assertThat(references(id(id))).isEqualTo(references);
            assertThat(media(photo)).isEqualTo(mediaBefore);
            assertThat(audit(id)).isEqualTo(history);
            assertThat(json(list(admin)).findValuesAsString("id")).contains(id.toString());
            detail(admin, id).andExpect(status().isOk());
            assertThat(map(cookie, OLD_BBOX, false).get("places").findValuesAsString("id")).contains(id.toString());
        });
        write(admin, deleteRequest(id)).andExpect(status().isNoContent());
        verifyNoInteractions(storage);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void concurrentPatchesMergeSeparateFieldsAndLastWriterWinsForTheSameField(boolean sameField) throws Exception {
        long admin = admin("SUPER_ADMIN", "ACTIVE");
        UUID id = place();
        String body = sameField ? "{\"name\":\"Second\"}" : "{\"address\":\"Second\"}";
        assertThat(race(admin, patchBody(id, "{\"name\":\"First\"}"), patchBody(id, body))).containsExactly(200, 200);
        assertThat(row(id)).containsEntry("name", sameField ? "Second" : "First");
        assertThat(row(id)).containsEntry("address", sameField ? null : "Second");
        assertThat(row(id)).containsEntry("image_media_id", null);
        assertThat(actions(id)).containsExactly("UPDATE_PLACE", "UPDATE_PLACE");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void concurrentPatchAndDeleteCannotReviveAPlace(boolean patchFirst) throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID id = place();
        long photo = image(admin, "UPLOADED");
        var edit = patchBody(id, "{\"name\":\"First\",\"mediaId\":\"" + photo + "\"}");
        var remove = deleteRequest(id);
        if (patchFirst) {
            assertThat(race(admin, edit, remove)).containsExactly(200, 204);
        } else {
            assertThat(race(admin, remove, edit)).containsExactly(204, 404);
        }
        assertThat(row(id).get("deleted_at")).isNotNull();
        assertThat(row(id)).containsEntry("name", patchFirst ? "First" : "Original")
                .containsEntry("image_media_id", patchFirst ? photo : null);
        if (patchFirst) {
            assertThat(actions(id)).containsExactly("UPDATE_PLACE", "DELETE_PLACE");
        } else {
            assertThat(actions(id)).containsExactly("DELETE_PLACE");
        }
        verifyNoInteractions(storage);
    }

    @Test
    void concurrentDeletesProduceOneSuccessAndOneAuditRecord() throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID id = place();
        assertThat(race(admin, deleteRequest(id), deleteRequest(id))).containsExactly(204, 404);
        var deleted = row(id);
        assertThat(deleted.get("deleted_at")).isNotNull();
        error(write(admin, deleteRequest(id)), 404, "PLACE_NOT_FOUND");
        assertThat(row(id)).isEqualTo(deleted);
        assertThat(actions(id)).containsExactly("DELETE_PLACE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"PATCH_PATCH", "POST_PATCH", "PATCH_POST", "SAME_PLACE"})
    void photoLockSerializesCompetingCommands(String scenario) throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID first = place();
        UUID second = scenario.equals("SAME_PLACE") ? first : place();
        long photo = image(admin, "UPLOADED");
        var patchFirst = patchBody(first, imageBody(photo));
        var patchSecond = patchBody(second, imageBody(photo));
        if (scenario.equals("POST_PATCH")) {
            assertThat(race(admin, createBody(photo), patchSecond)).containsExactly(201, 409);
        } else if (scenario.equals("PATCH_POST")) {
            assertThat(race(admin, patchFirst, createBody(photo))).containsExactly(200, 409);
        } else {
            assertThat(race(admin, patchFirst, patchSecond)).containsExactly(200, scenario.equals("SAME_PLACE") ? 200 : 409);
        }
        List<UUID> owners = jdbc.queryForList("SELECT public_id FROM places WHERE image_media_id = ?", UUID.class, photo);
        assertThat(owners).hasSize(1);
        UUID owner = owners.getFirst();
        if (scenario.equals("POST_PATCH")) {
            assertThat(owner).isNotIn(first, second);
            assertThat(actions(owner)).containsExactly("CREATE_PLACE");
        } else {
            assertThat(owner).isEqualTo(first);
            assertThat(actions(owner)).containsExactly("UPDATE_PLACE");
        }
        if (!first.equals(second)) {
            assertThat(row(second)).containsEntry("image_media_id", null);
            assertThat(actions(second)).isEmpty();
        }
        assertThat(row(owner)).containsEntry("image_url", url(photo)).containsEntry("deleted_at", null);
        verifyNoInteractions(storage);
    }

    @Test
    void simultaneousReplacementsOnTheSamePlaceKeepTheLastPhoto() throws Exception {
        long admin = admin("OPERATOR", "ACTIVE");
        UUID place = place();
        long old = image(admin, "UPLOADED");
        long first = image(admin, "UPLOADED");
        long last = image(admin, "UPLOADED");
        write(admin, patchBody(place, imageBody(old))).andExpect(status().isOk());
        assertThat(race(admin, patchBody(place, imageBody(first)), patchBody(place, imageBody(last))))
                .containsExactly(200, 200);
        assertThat(row(place)).containsEntry("image_media_id", last).containsEntry("image_url", url(last));
        assertThat(audit(place).stream().map(entry -> entry.get("detail")))
                .containsExactly("photo:linked", "photo:replaced", "photo:replaced");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM places WHERE image_media_id IN (?, ?)", Long.class, old, first))
                .isZero();
        assertThat(media(old)).containsEntry("status", "UPLOADED");
        assertThat(media(first)).containsEntry("status", "UPLOADED");
        verifyNoInteractions(storage);
    }

    private List<Integer> race(long admin, MockHttpServletRequestBuilder first, MockHttpServletRequestBuilder second)
            throws Exception {
        var pool = Executors.newSingleThreadExecutor();
        try {
            // The first MockMvc request joins this transaction. Hold its locks after the endpoint
            // finishes until PostgreSQL confirms the second connection is actually blocked.
            int[] firstStatus = new int[1];
            var pending = new TransactionTemplate(transactions).execute(transaction -> {
                int holder = jdbc.queryForObject("SELECT pg_backend_pid()", Integer.class);
                try {
                    firstStatus[0] = write(admin, first).andReturn().getResponse().getStatus();
                } catch (Exception exception) {
                    throw new AssertionError("First request failed", exception);
                }
                var waiting = pool.submit(() -> write(admin, second).andReturn().getResponse().getStatus());
                Instant deadline = Instant.now().plus(Duration.ofSeconds(8));
                while (Instant.now().isBefore(deadline) && !waiting.isDone()) {
                    if (Boolean.TRUE.equals(jdbc.queryForObject("""
                            SELECT EXISTS (SELECT 1 FROM pg_locks WHERE NOT granted AND ? = ANY(pg_blocking_pids(pid)))
                            """, Boolean.class, holder))) {
                        return waiting;
                    }
                    LockSupport.parkNanos(TimeUnit.MILLISECONDS.toNanos(15));
                }
                throw new AssertionError("PostgreSQL did not report the second request waiting for the first");
            });
            return List.of(firstStatus[0], pending.get(12, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
            assertThat(pool.awaitTermination(12, TimeUnit.SECONDS)).isTrue();
        }
    }

    private static MockHttpServletRequestBuilder patchBody(Object id, String body) {
        return patch(PATH + "/" + id).servletPath("/api/v1").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static MockHttpServletRequestBuilder createBody(long image) {
        return post(PATH).servletPath("/api/v1").contentType(MediaType.APPLICATION_JSON)
                .content(BASE.substring(0, BASE.length() - 1) + ",\"mediaId\":\"" + image + "\"}");
    }

    private static MockHttpServletRequestBuilder deleteRequest(Object id) {
        return delete(PATH + "/" + id).servletPath("/api/v1");
    }

    private static MockHttpServletRequestBuilder request(String method, Object id) {
        return method.equals("PATCH") ? patchBody(id, "{\"name\":\"New name\"}") : deleteRequest(id);
    }

    private static UsernamePasswordAuthenticationToken principal(long admin) {
        return UsernamePasswordAuthenticationToken.authenticated(new AdminPrincipal(admin), null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
    }

    private ResultActions write(long admin, MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request.with(csrf()).with(authentication(principal(admin))));
    }

    private ResultActions detail(long admin, UUID id) throws Exception {
        return mvc.perform(get(PATH + "/" + id).servletPath("/api/v1").with(authentication(principal(admin))));
    }

    private ResultActions list(long admin) throws Exception {
        return mvc.perform(get(PATH).servletPath("/api/v1").with(authentication(principal(admin)))).andExpect(status().isOk());
    }

    private JsonNode map(Cookie member, String bounds, boolean cluster) throws Exception {
        return json(mvc.perform(get("/api/v1/places").servletPath("/api/v1").cookie(member)
                .param("bbox", bounds).param("cluster", Boolean.toString(cluster))).andExpect(status().isOk()));
    }

    private static int nearbyCount(JsonNode map) {
        int count = map.get("places").size();
        for (JsonNode cluster : map.get("clusters")) {
            count += cluster.get("count").asInt();
        }
        return count;
    }

    private static JsonNode json(ResultActions result) throws Exception {
        return JSON.readTree(result.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private static void error(ResultActions result, int httpStatus, String code) throws Exception {
        result.andExpect(status().is(httpStatus)).andExpect(jsonPath("$.code").value(code));
    }

    private long admin(String role, String status) {
        return jdbc.queryForObject("""
                INSERT INTO admins(username,password_hash,role,status) VALUES (?,'test-only',?,?) RETURNING id
                """, Long.class, "adm-" + UUID.randomUUID(), role, status);
    }

    private long member() {
        return jdbc.queryForObject("INSERT INTO users(username) VALUES (?) RETURNING id", Long.class,
                "test" + UUID.randomUUID().toString().substring(0, 8));
    }

    private Cookie memberCookie(long member) {
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required
                """, member);
        return new Cookie(AuthCookies.ACCESS_TOKEN, tokens.issue(member).accessToken());
    }

    private UUID place() {
        return place("SYSTEM", "PUBLIC", false, 37.5665, 126.978);
    }

    private UUID place(String source, String visibility, boolean deleted, double lat, double lng) {
        return jdbc.queryForObject("""
                INSERT INTO places(name, category, source_type, visibility, location, created_at, updated_at, deleted_at)
                VALUES ('Original','CAFE',?,?, ST_SetSRID(ST_MakePoint(?,?),4326)::geography,
                        TIMESTAMPTZ '2025-01-01 00:00:00+00', TIMESTAMPTZ '2025-01-01 00:00:00+00',
                        CASE WHEN ? THEN now() ELSE NULL END) RETURNING public_id
                """, UUID.class, source, visibility, lng, lat, deleted);
    }

    private long image(long admin, String state) {
        long id = jdbc.queryForObject("""
                INSERT INTO media_files(admin_id,purpose,status,storage_key,mime_type,size_bytes)
                VALUES (?,'ADMIN_PLACE_IMAGE',?,?,'image/png',512) RETURNING id
                """, Long.class, admin, state, "admin-places/" + UUID.randomUUID() + ".png");
        if (state.equals("UPLOADED")) {
            jdbc.update("UPDATE media_files SET url = ? WHERE id = ?", url(id), id);
        }
        return id;
    }

    private static String url(long id) {
        return "https://example.invalid/images/" + id + ".png";
    }

    private static String imageBody(long id) {
        return "{\"mediaId\":\"" + id + "\"}";
    }

    private Map<String, Object> media(long id) {
        return jdbc.queryForMap("SELECT * FROM media_files WHERE id = ?", id);
    }

    private long id(UUID place) {
        return jdbc.queryForObject("SELECT id FROM places WHERE public_id = ?", Long.class, place);
    }

    private Map<String, Object> row(UUID place) {
        return jdbc.queryForMap("SELECT * FROM places WHERE public_id = ?", place);
    }

    private List<String> actions(UUID place) {
        return audit(place).stream().map(entry -> (String) entry.get("action_type")).toList();
    }

    private List<Map<String, Object>> audit(UUID place) {
        return jdbc.queryForList("SELECT * FROM admin_action_logs WHERE target_type = 'PLACE' AND target_id = ? ORDER BY id", id(place));
    }

    private void seedHours(UUID place) {
        long id = id(place);
        jdbc.update("INSERT INTO place_business_hours (place_id, day_of_week, open_time, close_time, is_closed) VALUES (?,1,480,600,false)", id);
        jdbc.update("INSERT INTO place_hours_exceptions (place_id, exception_date, is_closed) VALUES (?,DATE '2026-01-01',true)", id);
    }

    private Map<String, List<Map<String, Object>>> schedules(UUID place) {
        return rowsByPlace(id(place), List.of("place_business_hours", "place_hours_exceptions"));
    }

    private void seedReferences(long admin, long member, long place) {
        long saved = jdbc.queryForObject("INSERT INTO saved_places(user_id,place_id,source_type) VALUES (?,?,'SEARCH') RETURNING id",
                Long.class, member, place);
        long feed = jdbc.queryForObject("INSERT INTO feeds(user_id) VALUES (?) RETURNING id", Long.class, member);
        jdbc.update("INSERT INTO feed_places(feed_id,place_id) VALUES (?,?)", feed, place);
        long collection = jdbc.queryForObject("INSERT INTO collections(owner_id,title) VALUES (?,'Test') RETURNING id",
                Long.class, member);
        jdbc.update("INSERT INTO collection_places(collection_id,saved_place_id,place_id,sort_order) VALUES (?,?,?,0)",
                collection, saved, place);
        jdbc.update("""
                INSERT INTO place_submissions(submitter_user_id, name, category, location, status, reviewer_admin_id, reviewed_at, place_id)
                SELECT ?,name,category,location,'APPROVED',?,now(),id FROM places WHERE id = ?
                """, member, admin, place);
    }

    private Map<String, List<Map<String, Object>>> references(long place) {
        return rowsByPlace(place, REFERENCE_TABLES);
    }

    private Map<String, List<Map<String, Object>>> rowsByPlace(long place, List<String> tables) {
        Map<String, List<Map<String, Object>>> snapshot = new LinkedHashMap<>();
        for (String table : tables) {
            snapshot.put(table, jdbc.queryForList("SELECT * FROM " + table + " WHERE place_id = ? ORDER BY id", place));
        }
        return snapshot;
    }

    private void withRejectedWrite(String table, String predicate, CheckedAction action) throws Exception {
        jdbc.execute("ALTER TABLE " + table + " ADD CONSTRAINT reject_mutation_test CHECK (" + predicate + ") NOT VALID");
        try {
            action.run();
        } finally {
            jdbc.execute("ALTER TABLE " + table + " DROP CONSTRAINT reject_mutation_test");
        }
    }

    @FunctionalInterface
    private interface CheckedAction {
        void run() throws Exception;
    }
}
