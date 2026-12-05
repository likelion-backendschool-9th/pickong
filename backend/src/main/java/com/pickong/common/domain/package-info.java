/**
 * 공유 커널: Visibility, ViewerRelation, GeoPoint, BoundingBox, HangulQueryPolicy만 둡니다.
 * (BoundingBox: place 지도 · feed 지도 범위 게시물 장소, #300. HangulQueryPolicy: place 장소 이름 · collection 제목 검색어, #410)
 * 추가하려면 두 개 이상의 모듈이 같은 규칙으로 쓴다는 근거와 모든 모듈 담당자 리뷰가 필요합니다.
 * Spring · JPA · HTTP에 의존하지 않습니다.
 */
package com.pickong.common.domain;
