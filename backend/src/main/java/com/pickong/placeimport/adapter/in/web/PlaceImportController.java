package com.pickong.placeimport.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.placeimport.adapter.in.web.request.RequestImportRequest;
import com.pickong.placeimport.adapter.in.web.response.ImportJobResponse;
import com.pickong.placeimport.application.dto.RequestImportCommand;
import com.pickong.placeimport.application.port.in.PlaceImportUseCase;
import com.pickong.placeimport.domain.PlaceImportErrorCode;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI 링크 가져오기 (#333, common_blueprint 5.18). 모두 로그인이 필요하고 내 작업만 다룹니다.
 * 요청하면 작업이 만들어지고, 화면은 GET으로 상태를 polling하다가 DONE이면 후보 목록을 받습니다.
 * 고른 후보는 이 API가 아니라 저장 장소 API(POST /saved-places, 출처 LINK_IMPORT)로 저장합니다.
 */
@RestController
public class PlaceImportController {

    private final PlaceImportUseCase imports;

    public PlaceImportController(PlaceImportUseCase imports) {
        this.imports = imports;
    }

    /** POST /api/v1/place-imports — 링크 또는 텍스트로 작업 시작 (201). 같은 링크의 최근 결과가 있으면 바로 DONE */
    @PostMapping("/place-imports")
    @ResponseStatus(HttpStatus.CREATED)
    public ImportJobResponse request(@CurrentUser LoginUser me, @RequestBody RequestImportRequest request) {
        return ImportJobResponse.from(imports.request(new RequestImportCommand(me.userId(), request.url(), request.text())));
    }

    /** GET /api/v1/place-imports/{jobId} — 상태와 (끝났으면) 후보 목록 */
    @GetMapping("/place-imports/{jobId}")
    public ImportJobResponse get(@CurrentUser LoginUser me, @PathVariable String jobId) {
        return ImportJobResponse.from(imports.get(me.userId(), parseId(jobId)));
    }

    /** DELETE /api/v1/place-imports/{jobId} — 그만두기 (204). 이미 끝났으면 그대로 */
    @DeleteMapping("/place-imports/{jobId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@CurrentUser LoginUser me, @PathVariable String jobId) {
        imports.cancel(me.userId(), parseId(jobId));
    }

    /** 숫자가 아닌 id는 없는 작업과 같게 404로 답합니다. */
    private static long parseId(String jobId) {
        try {
            long id = Long.parseLong(jobId);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // 아래에서 404
        }
        throw new BusinessException(PlaceImportErrorCode.IMPORT_JOB_NOT_FOUND);
    }
}
