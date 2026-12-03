package com.pickong.placeimport.application.port.out;

import com.pickong.placeimport.application.dto.ExtractionRun;

/** import_extraction_runs 추가 (모델 없음, 추가만). */
public interface ExtractionRunPort {

    void record(ExtractionRun run);
}
