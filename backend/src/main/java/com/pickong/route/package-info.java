/**
 * 이동 경로 모듈: 외부 길찾기 호출, 이동 시간 · 거리 · 행렬, 캐시. 방문 순서 최적화는 plan 모듈이 담당합니다. 소유 테이블이 없어 persistence가 없습니다.
 *
 * <p>소유 테이블: 없음
 * <p>의존 모듈: place, monitoring(도보 경로 호출 횟수)
 * <p>설계: backend_blueprint.md 5.1.5
 */
package com.pickong.route;
