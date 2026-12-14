package com.lexguard.lexguardbackend.controllers;

import com.lexguard.lexguardbackend.dto.ChatMessageResponse;
import com.lexguard.lexguardbackend.dto.ChatRequest;
import com.lexguard.lexguardbackend.dto.ChatResponse;
import com.lexguard.lexguardbackend.dto.ChatSessionResponse;
import com.lexguard.lexguardbackend.service.DocumentChatService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class DocumentChatController {

    private final DocumentChatService documentChatService;

    public DocumentChatController(DocumentChatService documentChatService) {
        this.documentChatService = documentChatService;
    }

    @PostMapping("/documents/{documentId}/chat")
    public ResponseEntity<ChatResponse> chat(
            @PathVariable Long documentId,
            @Valid @RequestBody ChatRequest request
    ) {
        return ResponseEntity.ok(documentChatService.askQuestion(documentId, request));
    }

    @GetMapping("/documents/{documentId}/chat/sessions")
    public ResponseEntity<List<ChatSessionResponse>> getSessions(@PathVariable Long documentId) {
        return ResponseEntity.ok(documentChatService.getSessionsForDocument(documentId));
    }

    @GetMapping("/chat/sessions/{sessionId}/messages")
    public ResponseEntity<List<ChatMessageResponse>> getMessages(@PathVariable Long sessionId) {
        return ResponseEntity.ok(documentChatService.getMessagesForSession(sessionId));
    }
}