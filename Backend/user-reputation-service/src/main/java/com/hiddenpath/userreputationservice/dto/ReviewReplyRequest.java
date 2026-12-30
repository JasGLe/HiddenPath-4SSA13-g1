package com.hiddenpath.userreputationservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ReviewReplyRequest(@NotBlank @Size(max = 1000) String text) {}
