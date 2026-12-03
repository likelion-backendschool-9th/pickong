package com.pickong.moderation.application.dto;

/**
 * 신고 접수 때 기록할 증거 사진 (#362, report_media).
 *
 * @param mediaFileId 사진 기록 id
 * @param order       스냅샷 글의 [사진 n] 번호. 사진과 텍스트를 합친 게시물 항목 순서 (1부터)
 */
public record ReportEvidencePhoto(long mediaFileId, int order) {
}
