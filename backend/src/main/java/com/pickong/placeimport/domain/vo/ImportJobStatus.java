package com.pickong.placeimport.domain.vo;

/** 가져오기 작업 상태 (V52 CHECK). RUNNING만 바뀔 수 있고 나머지는 끝난 상태입니다. */
public enum ImportJobStatus {
    RUNNING,
    DONE,
    FAILED,
    CANCELED;

    public boolean isFinished() {
        return this != RUNNING;
    }
}
