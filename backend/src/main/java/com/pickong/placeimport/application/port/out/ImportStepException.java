package com.pickong.placeimport.application.port.out;

import com.pickong.placeimport.domain.vo.ImportFailure;

/** 작업 단계 실패. 외부 어댑터가 던지고, 실행 서비스가 재시도하거나 작업의 실패 사유로 남깁니다. */
public class ImportStepException extends RuntimeException {

    private final ImportFailure failure;

    public ImportStepException(ImportFailure failure) {
        super(failure.name());
        this.failure = failure;
    }

    public ImportStepException(ImportFailure failure, String detail, Throwable cause) {
        super(failure.name() + ": " + detail, cause);
        this.failure = failure;
    }

    public ImportFailure failure() {
        return failure;
    }
}
