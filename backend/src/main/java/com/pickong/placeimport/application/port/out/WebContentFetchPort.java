package com.pickong.placeimport.application.port.out;

import com.pickong.placeimport.application.dto.FetchedContent;
import com.pickong.placeimport.domain.vo.ImportSource;

/** 링크 본문 가져오기. 플랫폼에 맞는 방법으로 읽고, 내부 주소로 이어지는 링크는 막습니다. */
public interface WebContentFetchPort {

    /**
     * @param source 링크 대상 (ImportSource.isUrl)
     * @throws ImportStepException 열 수 없거나 막힌 주소 · 웹페이지가 아님
     */
    FetchedContent fetch(ImportSource source);
}
