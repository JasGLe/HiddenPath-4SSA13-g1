package com.hiddenpath.guideservice.mapper;

import com.hiddenpath.guideservice.dto.GuideResponse;
import com.hiddenpath.guideservice.entity.Guide;

public class GuideMapper {

    private GuideMapper() {
        // Utility class
    }

    public static GuideResponse toResponse(Guide guide) {
        return new GuideResponse(guide.getId(), guide.getKeycloakId());
    }
}
