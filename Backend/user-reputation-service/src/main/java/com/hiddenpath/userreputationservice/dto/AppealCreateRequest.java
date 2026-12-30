package com.hiddenpath.userreputationservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AppealCreateRequest(@NotBlank @Size(max = 2000) String message) {}
