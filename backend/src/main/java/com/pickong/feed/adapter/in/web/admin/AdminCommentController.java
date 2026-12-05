package com.pickong.feed.adapter.in.web.admin;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.feed.application.dto.AdminCommentPage;
import com.pickong.feed.application.port.in.AdminCommentQueryUseCase;
import com.pickong.feed.application.port.in.FeedModerationUseCase;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/comments")
public class AdminCommentController {

    private final AdminCommentQueryUseCase comments;
    private final FeedModerationUseCase moderation;

    public AdminCommentController(AdminCommentQueryUseCase comments, FeedModerationUseCase moderation) {
        this.comments = comments;
        this.moderation = moderation;
    }

    @GetMapping
    public AdminCommentPage list(@CurrentAdmin AdminPrincipal admin, @RequestParam(required = false) String q,
            @RequestParam(required = false) String filter, @RequestParam(defaultValue = "0") int page) {
        return comments.list(q, filter, page);
    }

    @PatchMapping("/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setHidden(@CurrentAdmin AdminPrincipal admin, @PathVariable long commentId,
            @RequestBody(required = false) SetFeedHiddenRequest body) {
        if (body == null || commentId <= 0) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        moderation.setCommentHidden(commentId, body.hiddenValue(), body.reasonValue(), admin.adminId(), null);
    }
}
