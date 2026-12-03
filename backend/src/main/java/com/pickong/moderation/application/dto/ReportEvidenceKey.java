package com.pickong.moderation.application.dto;

/**
 * 기록된 증거 사진의 저장소 파일 이름 (#362).
 *
 * @param storageKey 저장소 파일 이름
 * @param order      스냅샷 글의 [사진 n] 번호
 */
public record ReportEvidenceKey(String storageKey, int order) {
}
