package com.pickong.placeimport.application.port.in;

/** 작업 실행과 정리. 이 모듈의 비동기 리스너 · 예약 작업만 부릅니다. */
public interface ImportJobExecutionUseCase {

    /**
     * 수집 → 추출 → 매칭 → 마무리. 단계마다 상태를 저장하고, 그사이 사용자가 그만두면 다음 단계로 넘어가지 않습니다.
     * 진행 중이 아니거나 없는 작업이면 아무것도 하지 않습니다. 실패는 작업의 실패 사유로 남기고 예외를 던지지 않습니다.
     */
    void run(long jobId);

    /** 오래 멈춘 진행 중 작업(서버 재시작 · 실행 대기열이 가득 참)을 실패로. 바꾼 개수 */
    int failStaleJobs();

    /** 보관 기간이 지난 끝난 작업을 지움. 지운 개수 */
    int deleteExpiredJobs();
}
