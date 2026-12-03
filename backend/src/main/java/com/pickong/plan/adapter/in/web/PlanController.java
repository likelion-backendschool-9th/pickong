package com.pickong.plan.adapter.in.web;

import com.pickong.common.security.CurrentUser;
import com.pickong.common.security.LoginUser;
import com.pickong.plan.adapter.in.web.request.CreatePlanRequest;
import com.pickong.plan.adapter.in.web.request.RecordVisitsRequest;
import com.pickong.plan.adapter.in.web.request.UpdatePlanRequest;
import com.pickong.plan.adapter.in.web.response.PlanResponse;
import com.pickong.plan.application.port.in.PlanCommandUseCase;
import com.pickong.plan.application.port.in.PlanQueryUseCase;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * 내 일정 (#342). 모두 로그인이 필요하고, 쓰기(POST · PUT · DELETE)는 CSRF 헤더도 필요합니다.
 * 일정은 본인만 볼 수 있어 남의 일정은 어느 API든 404 PLAN_NOT_FOUND입니다.
 */
@RestController
public class PlanController {

    private final PlanQueryUseCase planQueryUseCase;
    private final PlanCommandUseCase planCommandUseCase;

    public PlanController(PlanQueryUseCase planQueryUseCase, PlanCommandUseCase planCommandUseCase) {
        this.planQueryUseCase = planQueryUseCase;
        this.planCommandUseCase = planCommandUseCase;
    }

    /** GET /api/v1/plans — 내 일정 전체, 날짜순. 프론트 PlanDto 배열 */
    @GetMapping("/plans")
    public List<PlanResponse> myPlans(@CurrentUser LoginUser user) {
        return planQueryUseCase.myPlans(user.userId()).stream().map(PlanResponse::from).toList();
    }

    /**
     * POST /api/v1/plans — 일정을 '계획 중'으로 만들고 201로 PlanDto를 돌려줍니다.
     * <ul>
     *   <li>400 PLAN_TITLE_REQUIRED · PLAN_TITLE_TOO_LONG(40자) · INVALID_PLAN_DATE · PLAN_REGION_TOO_LONG(30자) · PLAN_MEMO_TOO_LONG(100자)</li>
     *   <li>400 PLAN_PLACE_REQUIRED · DUPLICATE_PLAN_PLACE · TOO_MANY_PLAN_ITEMS(30곳) · INVALID_FIXED_TIME(HH:mm)</li>
     *   <li>404 PLACE_NOT_FOUND — 없거나 삭제됐거나 남의 비공개 장소 (하나라도 있으면 만들지 않음)</li>
     * </ul>
     */
    @PostMapping("/plans")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanResponse create(@CurrentUser LoginUser user, @RequestBody CreatePlanRequest request) {
        return PlanResponse.from(planCommandUseCase.create(request.toCommand(user.userId())));
    }

    /** GET /api/v1/plans/{planId} — 일정 상세. 404 PLAN_NOT_FOUND */
    @GetMapping("/plans/{planId}")
    public PlanResponse detail(@CurrentUser LoginUser user, @PathVariable String planId) {
        return PlanResponse.from(planQueryUseCase.getDetail(user.userId(), planId));
    }

    /**
     * PUT /api/v1/plans/{planId} — 장소 목록 저장(items) · 계획 완료 · 다시 수정(status) · 제목(title), 200 PlanDto.
     * <ul>
     *   <li>409 PLAN_DONE — 다녀온 일정의 장소 목록 · 상태를 바꾸려 함 (방문 기록으로 고침)</li>
     *   <li>400 INVALID_PLAN_STATUS — PLANNING · UPCOMING이 아님 · EMPTY_PLAN — 장소 없이 계획 완료</li>
     *   <li>400 · 404 — 만들기와 같은 입력 오류, 404 PLAN_NOT_FOUND</li>
     * </ul>
     */
    @PutMapping("/plans/{planId}")
    public PlanResponse update(@CurrentUser LoginUser user, @PathVariable String planId,
            @RequestBody UpdatePlanRequest request) {
        return PlanResponse.from(planCommandUseCase.update(request.toCommand(user.userId(), planId)));
    }

    /** DELETE /api/v1/plans/{planId} — 일정과 장소를 지웁니다, 204. 내 지도의 저장 · 방문 표시는 그대로입니다. 404 PLAN_NOT_FOUND */
    @DeleteMapping("/plans/{planId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUser LoginUser user, @PathVariable String planId) {
        planCommandUseCase.delete(user.userId(), planId);
    }

    /**
     * POST /api/v1/plans/{planId}/visits — 방문 기록. 처음 기록할 때와 다녀온 일정을 고칠 때 모두 쓰고, 일정은 '다녀옴'이 됩니다, 200 PlanDto.
     * 기록한 뒤의 장소 목록을 순서대로 받아, 실제로 다닌 순서로 옮기기 · 안 간 곳 빼기 · 들른 곳 추가를 한 번에 합니다.
     * 처음 다녀온 곳이 된 장소는 내 지도에 저장돼 있으면 '방문 완료'로 바뀝니다. 저장하지 않은 장소는 저장하지 않습니다.
     * <ul>
     *   <li>400 PLAN_ITEM_NOT_FOUND — 이 일정의 항목이 아니거나 장소가 맞지 않는 id · EMPTY_PLAN — 남는 장소가 없음</li>
     *   <li>400 DUPLICATE_PLAN_PLACE · TOO_MANY_PLAN_ITEMS · PLAN_PLACE_REQUIRED</li>
     *   <li>404 PLACE_NOT_FOUND — 장소가 없거나 넣을 수 없음 · PLAN_NOT_FOUND</li>
     * </ul>
     */
    @PostMapping("/plans/{planId}/visits")
    public PlanResponse recordVisits(@CurrentUser LoginUser user, @PathVariable String planId,
            @RequestBody RecordVisitsRequest request) {
        return PlanResponse.from(planCommandUseCase.recordVisits(request.toCommand(user.userId(), planId)));
    }
}
