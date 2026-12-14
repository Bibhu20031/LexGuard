package com.lexguard.lexguardbackend.repository;

import com.lexguard.lexguardbackend.entity.ChatSession;
import com.lexguard.lexguardbackend.entity.Document;
import com.lexguard.lexguardbackend.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ChatSessionRepository extends JpaRepository<ChatSession, Long> {

    Optional<ChatSession> findByIdAndUser(Long id, User user);

    Optional<ChatSession> findByIdAndDocumentAndUser(Long id, Document document, User user);

    List<ChatSession> findByDocumentAndUserOrderByUpdatedAtDesc(Document document, User user);
}