package com.pickong.creator.adapter.in.web.admin;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.creator.application.port.in.CreatorGradeAdminUseCase;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/creator-grades")
public class AdminCreatorGradeController {

    private final CreatorGradeAdminUseCase grades;

    public AdminCreatorGradeController(CreatorGradeAdminUseCase grades) {
        this.grades = grades;
    }

    @GetMapping
    public List<CreatorGradeResponse> list(@CurrentAdmin AdminPrincipal admin) {
        return grades.grades(admin.adminId()).stream().map(CreatorGradeResponse::from).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public CreatorGradeResponse create(@CurrentAdmin AdminPrincipal admin, @RequestBody String body) {
        var request = CreatorGradeRequest.create(body);
        return CreatorGradeResponse.from(grades.createGrade(admin.adminId(), request.name(), request.feeRate()));
    }

    @PatchMapping(value = "/{gradeId}", consumes = MediaType.APPLICATION_JSON_VALUE)
    public CreatorGradeResponse changeFee(@CurrentAdmin AdminPrincipal admin, @PathVariable String gradeId,
            @RequestBody String body) {
        return CreatorGradeResponse.from(grades.changeFeeRate(admin.adminId(), id(gradeId), CreatorGradeRequest.feeOnly(body)));
    }

    private static long id(String raw) {
        try {
            long id = Long.parseLong(raw);
            if (id > 0 && Long.toString(id).equals(raw)) {
                return id;
            }
        } catch (NumberFormatException ignored) {
            // 숫자가 아닌 경로는 공통 입력 오류로 응답합니다.
        }
        throw new BusinessException(CommonErrorCode.INVALID_INPUT);
    }
}
