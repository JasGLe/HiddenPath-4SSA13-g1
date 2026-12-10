
package com.hiddenpath.booking.client;

import java.util.UUID;

public record ExperienceResponse(
        UUID id,
        UUID guideId
) {
}
