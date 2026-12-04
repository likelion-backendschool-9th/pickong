package com.pickong.user.adapter.in.web;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.common.error.GlobalExceptionHandler;
import com.pickong.common.security.LoginUser;
import com.pickong.common.web.CurrentUserArgumentResolver;
import com.pickong.user.application.dto.UserProfile;
import com.pickong.user.application.port.in.UserSearchUseCase;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class UserSearchControllerTest {

    private static final long VIEWER = 7L;
    private static final UUID PUBLIC_ID = UUID.fromString("6f1e8c2a-1b4d-4e7a-9c3d-0a1b2c3d4e5f");

    @Mock
    UserSearchUseCase userSearch;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new UserSearchController(userSearch))
                .setControllerAdvice(new GlobalExceptionHandler())
                .setCustomArgumentResolvers(new CurrentUserArgumentResolver())
                .setMessageConverters(new JacksonJsonHttpMessageConverter(JsonMapper.builder().build()))
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("type=user면 보는 회원과 검색어를 넘기고, 프로필과 같은 UserDto 목록을 돌려준다")
    void searchUsers() throws Exception {
        login();
        given(userSearch.search(VIEWER, "@Kim")).willReturn(List.of(new UserProfile(
                PUBLIC_ID, "kimpick", "김픽", "https://img/p.png", "소개", "서울", 3, 10, 5, false, true, false)));

        mockMvc.perform(get("/search").param("type", "user").param("q", "@Kim"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("user"))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].id").value(PUBLIC_ID.toString()))
                .andExpect(jsonPath("$.items[0].username").value("kimpick"))
                .andExpect(jsonPath("$.items[0].nickname").value("김픽"))
                .andExpect(jsonPath("$.items[0].postCount").value(3))
                .andExpect(jsonPath("$.items[0].isFollowing").value(true))
                .andExpect(jsonPath("$.items[0].isMe").value(false))
                .andExpect(jsonPath("$.items[0].isBlocked").value(false));
    }

    @Test
    @DisplayName("q가 없으면 null로 넘기고 빈 목록을 돌려준다")
    void missingQuery() throws Exception {
        login();
        given(userSearch.search(VIEWER, null)).willReturn(List.of());

        mockMvc.perform(get("/search").param("type", "user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("user"))
                .andExpect(jsonPath("$.items.length()").value(0));
        verify(userSearch).search(VIEWER, null);
    }

    @Test
    @DisplayName("type이 없거나 place · 다른 값이면 400 INVALID_INPUT")
    void invalidType() throws Exception {
        login();
        for (String type : new String[] {null, "place", "USER", "unknown", ""}) {
            var request = get("/search").param("q", "kim");
            if (type != null) {
                request.param("type", type);
            }
            mockMvc.perform(request)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        verifyNoInteractions(userSearch);
    }

    @Test
    @DisplayName("로그인하지 않았으면 401")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/search").param("type", "user").param("q", "kim"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(userSearch);
    }

    private static void login() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new LoginUser(VIEWER), null, List.of()));
    }
}
