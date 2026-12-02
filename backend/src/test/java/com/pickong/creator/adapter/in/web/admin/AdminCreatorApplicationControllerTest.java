package com.pickong.creator.adapter.in.web.admin;

import static com.pickong.creator.application.port.in.CreatorReviewUseCase.ApplicationList.PENDING;
import static com.pickong.creator.application.port.in.CreatorReviewUseCase.ApplicationList.REVIEWED;
import static org.hamcrest.Matchers.nullValue;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.error.GlobalExceptionHandler;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.web.CurrentAdminArgumentResolver;
import com.pickong.creator.application.dto.AdminCreatorApplicationView;
import com.pickong.creator.application.dto.CreatorApplicationView;
import com.pickong.creator.application.port.in.CreatorReviewUseCase;
import com.pickong.creator.application.port.in.CreatorReviewUseCase.ApplicationList;
import com.pickong.creator.domain.vo.CreatorApplicationCategory;
import com.pickong.creator.domain.vo.CreatorApplicationStatus;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class AdminCreatorApplicationControllerTest {

    private static final String URL = "/admin/creators/apply";
    private static final long ADMIN_ID = 52;
    private static final UUID PUBLIC_ID = UUID.fromString("f7a49b9d-716d-49d4-85d1-32ec1bb4fd45");
    private static final OffsetDateTime SUBMITTED_AT = OffsetDateTime.parse("2026-12-01T04:00:00Z");

    @Mock CreatorReviewUseCase reviews;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new AdminCreatorApplicationController(reviews))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new CurrentAdminArgumentResolver())
                .setMessageConverters(new JacksonJsonHttpMessageConverter(JsonMapper.builder().build()))
                .build();
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new AdminPrincipal(ADMIN_ID), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void omittedStatusUsesPendingAndOnlyContractFieldsAreSerialized() throws Exception {
        var application = new CreatorApplicationView(PUBLIC_ID, CreatorApplicationCategory.FOOD, "신청 소개",
                "신청 활동 계획", null, CreatorApplicationStatus.PENDING, SUBMITTED_AT, null, null);
        given(reviews.applications(ADMIN_ID, PENDING)).willReturn(List.of(
                new AdminCreatorApplicationView(application, UUID.randomUUID(), "example_user", "예시 사용자", null, true)));

        mvc.perform(get(URL))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{
                          "id":"f7a49b9d-716d-49d4-85d1-32ec1bb4fd45",
                          "applicant":{"username":"example_user","nickname":"예시 사용자","profileImageUrl":null},
                          "category":"FOOD","channelUrl":null,"intro":"신청 소개","plan":"신청 활동 계획",
                          "status":"PENDING","reviewable":true,"submittedAt":"2026-12-01T04:00:00Z",
                          "reviewedAt":null,"rejectReason":null
                        }]
                        """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "REVIEWED"})
    void explicitStatusIsDelegated(String statusValue) throws Exception {
        given(reviews.applications(ADMIN_ID, ApplicationList.valueOf(statusValue))).willReturn(List.of());
        mvc.perform(get(URL).queryParam("status", statusValue))
                .andExpect(status().isOk()).andExpect(content().json("[]", JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPROVED", "REJECTED", "SUSPENDED", "NONE", "ALL", "pending", "reviewed", "",
            "   ", "INVALID", " PENDING", "PENDING " , "PENDING,REVIEWED"})
    void invalidStatusUsesCommonErrorAndNeverQueries(String invalid) throws Exception {
        mvc.perform(get(URL).queryParam("status", invalid))
                .andExpect(status().isBadRequest())
                .andExpect(content().json("""
                        {"status":400,"code":"INVALID_INPUT","message":"입력값을 확인해 주세요."}
                        """, JsonCompareMode.STRICT));
        verifyNoInteractions(reviews);
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "REVIEWED", ""})
    void rejectsDuplicateStatusEvenWhenValuesMatch(String second) throws Exception {
        mvc.perform(get(URL).queryParam("status", "PENDING", second))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(reviews);
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPROVED", "REJECTED"})
    void completedRoundKeepsDecisionAndNullableFields(String decision) throws Exception {
        var state = CreatorApplicationStatus.valueOf(decision);
        String reason = state == CreatorApplicationStatus.REJECTED ? "내용 보완이 필요합니다." : null;
        var application = new CreatorApplicationView(PUBLIC_ID, CreatorApplicationCategory.CAFE, "신청 소개", "활동 계획",
                "https://example.invalid/channel", state, SUBMITTED_AT, SUBMITTED_AT.plusHours(1), reason);
        given(reviews.applications(ADMIN_ID, REVIEWED)).willReturn(List.of(new AdminCreatorApplicationView(
                application, UUID.randomUUID(), "member_name", null, "https://example.invalid/avatar", false)));

        mvc.perform(get(URL).queryParam("status", "REVIEWED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value(decision))
                .andExpect(jsonPath("$[0].reviewable").value(false))
                .andExpect(jsonPath("$[0].reviewedAt").value("2026-12-01T05:00:00Z"))
                .andExpect(jsonPath("$[0].rejectReason").value(reason == null ? nullValue() : org.hamcrest.Matchers.is(reason)))
                .andExpect(jsonPath("$[0].applicant.nickname").value("member_name"))
                .andExpect(jsonPath("$[0].applicant.profileImageUrl").value("https://example.invalid/avatar"))
                .andExpect(jsonPath("$[0].channelUrl").value("https://example.invalid/channel"));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, 2, 2147483648L})
    void countUsesDedicatedQueryAndSerializesAnInteger(long count) throws Exception {
        given(reviews.pendingCount(ADMIN_ID)).willReturn(count);
        mvc.perform(get(URL + "/count"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"pendingCreatorApplications\":" + count + "}", JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/count"})
    void dbFailureReturnsSanitized500ForBothEndpoints(String suffix) throws Exception {
        var failure = new DataAccessResourceFailureException("fixture SELECT intro FROM creator_applications");
        if (suffix.isEmpty()) {
            given(reviews.applications(ADMIN_ID, PENDING)).willThrow(failure);
        } else {
            given(reviews.pendingCount(ADMIN_ID)).willThrow(failure);
        }
        mvc.perform(get(URL + suffix))
                .andExpect(status().isInternalServerError())
                .andExpect(content().json("""
                        {"status":500,"code":"INTERNAL_SERVER_ERROR","message":"서버 오류가 발생했습니다"}
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void existingApplicationPermissionFailureUsesCommon403() throws Exception {
        given(reviews.pendingCount(ADMIN_ID)).willThrow(new BusinessException(CommonErrorCode.FORBIDDEN));
        mvc.perform(get(URL + "/count"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
