package com.pickong.moderation.application.dto;

/**
 * 관리자 화면에 보여 줄 증거 사진 (#362).
 *
 * @param url   서명 주소
 * @param order 스냅샷 글의 [사진 n] 번호. 화면 라벨에 이 번호를 써서 글과 사진을 맞춰 봄
 */
public record ReportEvidenceImage(String url, int order) {
}
