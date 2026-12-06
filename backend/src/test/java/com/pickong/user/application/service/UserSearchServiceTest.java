package com.pickong.user.application.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.pickong.user.application.dto.UserProfile;
import com.pickong.user.application.port.in.UserSearchUseCase;
import com.pickong.user.application.port.out.UserSearchPort;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserSearchServiceTest {

    private static final long VIEWER = 1L;

    @Mock
    UserSearchPort users;

    @InjectMocks
    UserSearchService service;

    @Test
    @DisplayName("검색어의 앞뒤 공백과 맨 앞의 @ 하나를 떼고 소문자로 맞춰 최대 50명을 찾는다")
    void normalizesQuery() {
        UserProfile found = profile("pickong_kim");
        given(users.search(VIEWER, "pick", UserSearchUseCase.MAX_RESULTS)).willReturn(List.of(found));

        assertThat(service.search(VIEWER, "  @PicK ")).containsExactly(found);
        verify(users).search(VIEWER, "pick", 50);
    }

    @Test
    @DisplayName("@는 맨 앞의 하나만 뗀다")
    void stripsOnlyOneLeadingAt() {
        assertThat(UserSearchService.normalize("@@kim")).isEqualTo("@kim");
        assertThat(UserSearchService.normalize("ki@m")).isEqualTo("ki@m");
        assertThat(UserSearchService.normalize("@ Kim")).isEqualTo("kim");
    }

    @Test
    @DisplayName("밑줄 · 마침표는 그대로 넘긴다")
    void keepsUsernameSymbols() {
        assertThat(UserSearchService.normalize("Pick_Kong.01")).isEqualTo("pick_kong.01");
    }

    @Test
    @DisplayName("검색어가 없거나 공백 · @뿐이면 찾지 않고 빈 목록")
    void emptyQuery() {
        for (String query : new String[] {null, "", "   ", "@", " @ "}) {
            assertThat(service.search(VIEWER, query)).isEmpty();
        }
        verifyNoInteractions(users);
    }

    private static UserProfile profile(String username) {
        return new UserProfile(UUID.randomUUID(), username, null, null, null, null, 0, 0, 0, false, false, false);
    }
}
