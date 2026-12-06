package com.pickong.placeimport.domain.vo;

/** 작업 단계. 번호가 import_jobs.step이고, 시작 전은 0입니다. */
public enum ImportStep {
    /** 링크 본문 가져오기 (텍스트 입력이면 바로 지나감) */
    FETCH(1),
    /** LLM으로 장소 이름 · 주소 추출 */
    EXTRACT(2),
    /** 우리 DB 장소와 맞추기 */
    MATCH(3),
    /** 후보 목록 저장 */
    FINALIZE(4);

    public static final int TOTAL = 4;

    private final int number;

    ImportStep(int number) {
        this.number = number;
    }

    public int number() {
        return number;
    }
}
