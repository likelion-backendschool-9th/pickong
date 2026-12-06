package com.pickong.place.adapter.in.web;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.common.domain.BoundingBox;
import com.pickong.common.domain.GeoPoint;
import com.pickong.common.error.GlobalExceptionHandler;
import com.pickong.common.security.LoginUser;
import com.pickong.common.web.CurrentUserArgumentResolver;
import com.pickong.place.application.dto.BuildingScope;
import com.pickong.place.application.dto.MapPlaceSearchItem;
import com.pickong.place.application.port.in.MapPlaceSearchUseCase;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class MapPlaceSearchControllerTest {

    private static final long VIEWER = 7L;
    private static final UUID SYSTEM_ID = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID CUSTOM_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    @Mock
    MapPlaceSearchUseCase mapPlaceSearch;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new MapPlaceSearchController(mapPlaceSearch))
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
    @DisplayName("장소 목록을 프론트 PlaceDto 모양으로 돌려준다: isCustom은 CUSTOM 출처만 true, 영업시간은 null")
    void searchPlaces() throws Exception {
        login();
        given(mapPlaceSearch.search(VIEWER, "스타벅스", null, null)).willReturn(List.of(
                new MapPlaceSearchItem(SYSTEM_ID, "스타벅스 강남", "서울 강남구", "역삼동", 37.5, 127.03,
                        "CAFE", "SYSTEM", "PUBLIC", null, "https://img/s.jpg"),
                new MapPlaceSearchItem(CUSTOM_ID, "스타벅스 앞 벤치", null, null, 37.51, 127.04,
                        "ETC", "CUSTOM", "PRIVATE", "내가 만든 곳", null)));

        mockMvc.perform(get("/places/search").param("q", "스타벅스"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(SYSTEM_ID.toString()))
                .andExpect(jsonPath("$[0].name").value("스타벅스 강남"))
                .andExpect(jsonPath("$[0].address").value("서울 강남구"))
                .andExpect(jsonPath("$[0].region").value("역삼동"))
                .andExpect(jsonPath("$[0].lat").value(37.5))
                .andExpect(jsonPath("$[0].lng").value(127.03))
                .andExpect(jsonPath("$[0].category").value("CAFE"))
                .andExpect(jsonPath("$[0].isCustom").value(false))
                .andExpect(jsonPath("$[0].visibility").value("PUBLIC"))
                .andExpect(jsonPath("$[0].imageUrl").value("https://img/s.jpg"))
                .andExpect(jsonPath("$[0].businessHours").doesNotExist())
                .andExpect(jsonPath("$[1].isCustom").value(true))
                .andExpect(jsonPath("$[1].visibility").value("PRIVATE"))
                .andExpect(jsonPath("$[1].description").value("내가 만든 곳"));
    }

    @Test
    @DisplayName("lat · lng를 함께 주면 지도 중심으로 넘긴다")
    void passesCenter() throws Exception {
        login();
        given(mapPlaceSearch.search(VIEWER, "카페", new GeoPoint(37.5, 127.0), null)).willReturn(List.of());

        mockMvc.perform(get("/places/search").param("q", "카페").param("lat", "37.5").param("lng", "127.0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(mapPlaceSearch).search(VIEWER, "카페", new GeoPoint(37.5, 127.0), null);
    }

    @Test
    @DisplayName("q가 없으면 null로 넘기고 유스케이스 결과(빈 목록)를 돌려준다")
    void missingQuery() throws Exception {
        login();
        given(mapPlaceSearch.search(VIEWER, null, null, null)).willReturn(List.of());

        mockMvc.perform(get("/places/search"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @ParameterizedTest(name = "lat={0}, lng={1}")
    @CsvSource(nullValues = "-", value = {
            "37.5, -",       // 하나만
            "-, 127.0",
            "abc, 127.0",    // 숫자 아님
            "NaN, 127.0",    // NaN은 범위 검사를 통과하므로 따로 거름
            "37.5, Infinity",
            "91, 127.0",     // 범위 밖
            "37.5, 181",
    })
    @DisplayName("지도 중심이 틀리면 400 INVALID_INPUT이고 검색하지 않는다")
    void invalidCenter(String lat, String lng) throws Exception {
        login();
        MockHttpServletRequestBuilder request = get("/places/search").param("q", "카페");
        if (lat != null) {
            request.param("lat", lat);
        }
        if (lng != null) {
            request.param("lng", lng);
        }

        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(mapPlaceSearch);
    }

    @Test
    @DisplayName("address · bbox를 함께 주면 앞뒤 공백을 뺀 주소와 영역을 건물 범위로 넘긴다 (#264)")
    void passesBuildingScope() throws Exception {
        login();
        BuildingScope building = new BuildingScope("올림픽로 300", new BoundingBox(127.1025, 37.5125, 127.1045, 37.5135));
        given(mapPlaceSearch.search(VIEWER, "카페", null, building)).willReturn(List.of());

        mockMvc.perform(get("/places/search").param("q", "카페")
                        .param("address", "  올림픽로 300 ").param("bbox", "127.1025, 37.5125,127.1045,37.5135"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        verify(mapPlaceSearch).search(VIEWER, "카페", null, building);
    }

    @Test
    @DisplayName("공백뿐인 address만 주면 주지 않은 것으로 보고 전체에서 찾는다")
    void blankAddressAlone() throws Exception {
        login();
        given(mapPlaceSearch.search(VIEWER, "카페", null, null)).willReturn(List.of());

        mockMvc.perform(get("/places/search").param("q", "카페").param("address", "  "))
                .andExpect(status().isOk());

        verify(mapPlaceSearch).search(VIEWER, "카페", null, null);
    }

    @ParameterizedTest(name = "address={0}, bbox={1}")
    @CsvSource(nullValues = "-", delimiter = '|', value = {
            "올림픽로 300 | -",                                   // 하나만
            "-            | 127.10,37.51,127.11,37.52",
            "' '          | 127.10,37.51,127.11,37.52",          // 공백 주소 + 영역
            "올림픽로 300 | 127.10,37.51,127.11",                 // 세 값
            "올림픽로 300 | 127.10,abc,127.11,37.52",             // 숫자 아님
            "올림픽로 300 | 127.10,NaN,127.11,37.52",
            "올림픽로 300 | 127.11,37.51,127.10,37.52",           // 서 > 동
            "올림픽로 300 | 127.10,37.51,127.11,91",              // 범위 밖
            "올림픽로 300 | 127.0,37.0,127.5,37.5",               // 한 변이 16km 넘음
    })
    @DisplayName("건물 범위가 틀리면 400 INVALID_INPUT이고 검색하지 않는다")
    void invalidBuildingScope(String address, String bbox) throws Exception {
        login();
        MockHttpServletRequestBuilder request = get("/places/search").param("q", "카페");
        if (address != null) {
            request.param("address", address);
        }
        if (bbox != null) {
            request.param("bbox", bbox);
        }

        mockMvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(mapPlaceSearch);
    }

    @Test
    @DisplayName("건물 범위와 지도 중심을 함께 주면 400 INVALID_INPUT")
    void buildingWithCenter() throws Exception {
        login();

        mockMvc.perform(get("/places/search").param("q", "카페").param("lat", "37.5").param("lng", "127.1")
                        .param("address", "올림픽로 300").param("bbox", "127.10,37.51,127.11,37.52"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        verifyNoInteractions(mapPlaceSearch);
    }

    @Test
    @DisplayName("로그인하지 않았으면 401")
    void requiresLogin() throws Exception {
        mockMvc.perform(get("/places/search").param("q", "카페"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        verifyNoInteractions(mapPlaceSearch);
    }

    private static void login() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(new LoginUser(VIEWER), null, List.of()));
    }
}
