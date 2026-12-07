package com.pickong.creator.adapter.in.web.admin;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.creator.application.port.in.CreatorGradeAdminUseCase;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/creators/{userId}/grade")
public class AdminCreatorGradeAssignmentController {

    private final CreatorGradeAdminUseCase grades;

    public AdminCreatorGradeAssignmentController(CreatorGradeAdminUseCase grades) {
        this.grades = grades;
    }

    @GetMapping
    public CreatorGradeAssignmentResponse assignment(@CurrentAdmin AdminPrincipal admin, @PathVariable String userId) {
        return CreatorGradeAssignmentResponse.from(grades.assignment(admin.adminId(), id(userId)));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public CreatorGradeAssignmentResponse assign(@CurrentAdmin AdminPrincipal admin, @PathVariable String userId,
            @RequestBody String body) {
        return CreatorGradeAssignmentResponse.from(grades.assignGrade(admin.adminId(), id(userId),
                AssignCreatorGradeRequest.parse(body).gradeId()));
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
