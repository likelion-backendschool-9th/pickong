package com.pickong.user.adapter.in.web.response;

import com.pickong.user.application.dto.InterestCatalogGroup;
import java.util.List;

/**
 * 관심사 목록 응답 (#595)
 * <pre>{@code
 * { "groups": [ { "group": "PLACE", "min": 1, "max": 3,
 *                 "items": [ { "code": "CAFE_TOUR", "label": "카페 투어", "category": "CAFE" }, ... ] }, ... ] }
 * }</pre>
 */
public record InterestCatalogResponse(List<InterestCatalogGroup> groups) {
}
