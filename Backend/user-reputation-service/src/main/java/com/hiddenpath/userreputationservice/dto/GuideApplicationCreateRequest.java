package com.hiddenpath.userreputationservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record GuideApplicationCreateRequest(
        @NotBlank @Size(max = 100) String city,
        @NotBlank @Size(max = 200) String languages,
        @NotBlank @Size(max = 2000) String motivation) {}
