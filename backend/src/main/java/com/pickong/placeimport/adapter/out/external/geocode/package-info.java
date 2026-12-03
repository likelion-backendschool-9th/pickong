/**
 * 주소 → 좌표 (AddressGeocodePort 구현). 행정안전부 도로명주소 API(주소 검색 → 좌표제공)를 부르고,
 * 좌표제공 API의 UTM-K(EPSG:5179) 좌표를 PostGIS로 WGS84 위도 · 경도로 바꿉니다.
 * 카카오 · 네이버 · 브이월드 지오코딩은 결과 저장 제한이 있어 쓰지 않습니다(#333).
 */
package com.pickong.placeimport.adapter.out.external.geocode;
