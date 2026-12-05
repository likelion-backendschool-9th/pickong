package com.pickong.media.application.dto;

/**
 * 정리 스케줄러 한 번 실행 결과 (#307).
 *
 * @param deleted 기록 · 저장소 파일을 지운 사진 수
 * @param skipped 고른 뒤 그 사이 연결되는 등 더 이상 정리 대상이 아니어서 건너뛴 사진 수
 * @param failed  저장소 · DB 오류로 지우지 못한 사진 수. 기록이 남아 다음 실행에서 다시 시도함
 */
public record CleanupResult(int deleted, int skipped, int failed) {
}
