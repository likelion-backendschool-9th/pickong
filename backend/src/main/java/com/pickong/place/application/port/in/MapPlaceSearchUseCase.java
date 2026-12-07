package com.pickong.place.application.port.in;

import com.pickong.common.domain.GeoPoint;
import com.pickong.place.application.dto.BuildingScope;
import com.pickong.place.application.dto.MapPlaceSearchItem;
import java.util.List;

/**
 * 지도 검색 · 장소 고르기가 함께 쓰는 장소 검색 (common 5.20, #366).
 * HTTP는 {@code GET /places/search}(#430, {@code MapPlaceSearchController}), 복합건물 범위는 #264입니다.
 * 링크 가져오기의 {@code PlaceSearchUseCase}와는 별개입니다.
 */
public interface MapPlaceSearchUseCase {

    /**
     * 한 번에 돌려주는 최대 장소 수 (#432). 순위가 완전 일치 > 앞부분 > 포함 > 유사도라 찾는 장소는 위에 있습니다.
     * 지도 검색 · 장소 직접 추가 · DM 장소 첨부 · 일정 장소 고르기 · 링크 가져오기 위치 바로잡기가 모두 이 개수입니다.
     */
    int MAX_RESULTS = 8;

    /**
     * 장소 이름으로 찾습니다. 완전 일치, 앞부분 일치, 포함, 유사도 순이고,
     * {@code center}가 있으면 같은 단계 안에서 가까운 순입니다.
     * 역({@code STATION})은 검색어에 "역"이 있을 때만 넣습니다.
     * 삭제되지 않은 공개 장소와, 보는 회원이 만든 비공개 장소만 나옵니다.
     *
     * @param viewerId 보는 회원. null이면 공개 장소만
     * @param query    검색어. 앞뒤 공백은 빼고, 비어 있거나 한글 자음 한 글자뿐이면({@code ㅂ}, #432) 조회하지 않고 빈 목록
     * @param center   지도 중심. null이면 거리로 정렬하지 않음
     * @param building 복합 건물 범위. 있으면 주소가 같고 건물 영역 안에 있는 장소만. null이면 전체
     */
    List<MapPlaceSearchItem> search(Long viewerId, String query, GeoPoint center, BuildingScope building);
}
