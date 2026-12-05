package com.pickong.placeimport.domain.event;

/** 새 작업이 저장됨. 커밋된 뒤 비동기 실행을 시작합니다 (모듈 내부용). */
public record ImportJobRequestedEvent(long jobId) {
}
