package com.lexguard.lexguardbackend.dto;

import java.time.LocalDateTime;

public record ChatSessionResponse(
        Long sessionId,
        Long documentId,
        String title,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}