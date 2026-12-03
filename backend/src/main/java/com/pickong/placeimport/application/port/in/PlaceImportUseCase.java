package com.pickong.placeimport.application.port.in;

import com.pickong.placeimport.application.dto.ImportJobResult;
import com.pickong.placeimport.application.dto.RequestImportCommand;

/** 링크 가져오기 요청 · 상태 조회 · 그만두기. 모두 본인 작업만 다룹니다. */
public interface PlaceImportUseCase {

    /**
     * 작업을 만들고 커밋 뒤 비동기로 실행합니다. 같은 링크의 최근 결과가 있으면 다시 분석하지 않고 바로 끝난 작업을 돌려줍니다.
     * 400: 입력 형식, 429: 진행 중인 작업 · 하루 요청 수 제한
     */
    ImportJobResult request(RequestImportCommand command);

    /** 상태와 (끝났으면) 후보 목록. 없거나 남의 작업이면 404 */
    ImportJobResult get(long userId, long jobId);

    /** 진행 중이면 그만둠. 이미 끝났으면 그대로 둠. 없거나 남의 작업이면 404 */
    void cancel(long userId, long jobId);
}
