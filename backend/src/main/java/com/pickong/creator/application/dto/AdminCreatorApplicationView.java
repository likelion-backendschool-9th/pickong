package com.pickong.creator.application.dto;

import java.util.UUID;

public record AdminCreatorApplicationView(CreatorApplicationView application, UUID userPublicId, String username,
        String displayName, String profileImageUrl, boolean reviewable) {
}
