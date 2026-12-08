package com.pickong.monitoring.adapter.in.web;

import com.pickong.common.error.BusinessException;
import com.pickong.common.error.CommonErrorCode;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.CurrentAdmin;
import com.pickong.monitoring.application.dto.ApiUsageView;
import com.pickong.monitoring.application.dto.ApiUsageView.ApiItem;
import com.pickong.monitoring.application.port.in.ApiUsageUseCase;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
public class AdminApiUsageController {

    private final ApiUsageUseCase usage;

    public AdminApiUsageController(ApiUsageUseCase usage) {
        this.usage = usage;
    }

    @GetMapping("/admin/api-usage")
    public ApiUsageView list(@CurrentAdmin AdminPrincipal admin) {
        return usage.list(admin.adminId());
    }

    @PutMapping("/admin/api-usage/{id}/limit")
    public ApiItem updateLimit(@CurrentAdmin AdminPrincipal admin, @PathVariable String id, @RequestBody JsonNode body) {
        if (body == null || !body.isObject() || body.get("monthlyLimit") == null || body.get("blockOnLimit") == null
                || !body.get("blockOnLimit").isBoolean()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT);
        }
        JsonNode limitNode = body.get("monthlyLimit");
        Integer monthlyLimit = null;
        if (!limitNode.isNull()) {
            if (!limitNode.isIntegralNumber() || !limitNode.canConvertToInt()) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            int value = limitNode.intValue();
            if (value < 1 || value > 10_000_000) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT);
            }
            monthlyLimit = value;
        }
        return usage.updateLimit(admin.adminId(), id, monthlyLimit, body.get("blockOnLimit").booleanValue());
    }
}
