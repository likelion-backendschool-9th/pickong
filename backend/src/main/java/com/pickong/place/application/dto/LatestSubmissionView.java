package com.pickong.place.application.dto;

/**
 * 회원 원본 장소를 대상으로 한 가장 최근 제보 (#519). 저장 목록에서 회원 본인에게 보여 줍니다.
 * 다른 모듈이 place 도메인 타입을 쓰지 않도록 상태는 이름 문자열입니다.
 *
 * @param status PENDING · APPROVED · REJECTED
 * @param rejectReason 반려 사유. 반려가 아니면 null
 */
public record LatestSubmissionView(String status, String rejectReason) {
}
