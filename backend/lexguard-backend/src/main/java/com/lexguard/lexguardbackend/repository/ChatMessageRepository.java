package com.lexguard.lexguardbackend.repository;

import com.lexguard.lexguardbackend.entity.ChatMessage;
import com.lexguard.lexguardbackend.entity.ChatSession;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {

    List<ChatMessage> findBySessionOrderByCreatedAtAsc(ChatSession session);

    List<ChatMessage> findBySessionOrderByCreatedAtDesc(ChatSession session, Pageable pageable);
}