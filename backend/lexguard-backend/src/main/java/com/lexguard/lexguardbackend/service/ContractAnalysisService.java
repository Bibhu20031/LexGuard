package com.lexguard.lexguardbackend.service;

import com.lexguard.lexguardbackend.dto.ContractAnalysisResponse;
import com.lexguard.lexguardbackend.dto.RiskAnalysisRequest;
import com.lexguard.lexguardbackend.dto.RiskAnalysisResponse;
import com.lexguard.lexguardbackend.entity.Clause;
import com.lexguard.lexguardbackend.entity.Document;
import com.lexguard.lexguardbackend.entity.User;
import com.lexguard.lexguardbackend.repository.ClauseRepository;
import com.lexguard.lexguardbackend.repository.DocumentRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
public class ContractAnalysisService {

    private final DocumentRepository documentRepository;
    private final ClauseRepository clauseRepository;
    private final CurrentUserService currentUserService;
    private final ClauseRetrievalService clauseRetrievalService;
    private final GeminiRiskAnalysisService geminiRiskAnalysisService;
    private final RiskScoringService riskScoringService;

    public ContractAnalysisService(
            DocumentRepository documentRepository,
            ClauseRepository clauseRepository,
            CurrentUserService currentUserService,
            ClauseRetrievalService clauseRetrievalService,
            GeminiRiskAnalysisService geminiRiskAnalysisService,
            RiskScoringService riskScoringService
    ) {
        this.documentRepository = documentRepository;
        this.clauseRepository = clauseRepository;
        this.currentUserService = currentUserService;
        this.clauseRetrievalService = clauseRetrievalService;
        this.geminiRiskAnalysisService = geminiRiskAnalysisService;
        this.riskScoringService = riskScoringService;
    }

    public ContractAnalysisResponse analyzeDocument(Long documentId) {

        User user = currentUserService.getCurrentUser();

        Document document = documentRepository
                .findByIdAndUser(documentId, user)
                .orElseThrow(() -> new RuntimeException("Document not found"));

        List<Clause> clauses = clauseRepository.findByDocument(document);

        // 1. Single Redis MGET for all clauses at once
        List<String> clauseTexts = clauses.stream()
                .map(Clause::getClauseText)
                .toList();

        List<RiskAnalysisResponse> aiAnalyses = new ArrayList<>(
                geminiRiskAnalysisService.getCachedAnalyses(clauseTexts)
        );

        List<Integer> missIndices = new ArrayList<>();
        List<RiskAnalysisRequest> missRequests = new ArrayList<>();

        // 2. Only fetch RAG context for cache misses
        for (int i = 0; i < clauses.size(); i++) {
            if (aiAnalyses.get(i) != null) {
                continue;
            }

            Clause clause = clauses.get(i);
            List<org.springframework.ai.document.Document> similarClauses =
                    clauseRetrievalService.findSimilarClauses(
                            clause.getClauseText(),
                            1,
                            clause.getId()
                    );

            String context = similarClauses.stream()
                    .map(org.springframework.ai.document.Document::getText)
                    .reduce("", (a, b) -> a + "\n\n" + b);

            missIndices.add(i);
            missRequests.add(new RiskAnalysisRequest(clause.getClauseText(), context));
        }

        // 3. Call Gemini in batches for all cache misses
        if (!missRequests.isEmpty()) {
            List<RiskAnalysisResponse> freshAnalyses = geminiRiskAnalysisService.analyzeClausesBatch(missRequests);
            for (int j = 0; j < missIndices.size(); j++) {
                aiAnalyses.set(missIndices.get(j), freshAnalyses.get(j));
            }
        }

        // 4. Calculate final risk scores and track only clauses that actually changed
        List<RiskAnalysisResponse> finalAnalyses = new ArrayList<>(clauses.size());
        List<Clause> clausesToUpdate = new ArrayList<>();

        for (int i = 0; i < clauses.size(); i++) {
            Clause clause = clauses.get(i);
            RiskAnalysisResponse aiAnalysis = aiAnalyses.get(i);

            Integer finalRiskScore = riskScoringService.calculateRiskScore(
                    aiAnalysis.getRiskLevel(),
                    clause.getClauseText()
            );

            String finalRiskLevel = riskScoringService.determineRiskLevel(finalRiskScore);
            Double newScore = finalRiskScore.doubleValue();
            String newExplanation = aiAnalysis.getExplanation();

            boolean changed = !Objects.equals(newScore, clause.getRiskScore())
                    || !Objects.equals(finalRiskLevel, clause.getRiskLevel())
                    || !Objects.equals(newExplanation, clause.getRiskExplanation());

            if (changed) {
                clause.setRiskScore(newScore);
                clause.setRiskLevel(finalRiskLevel);
                clause.setRiskExplanation(newExplanation);
                clausesToUpdate.add(clause);
            }

            finalAnalyses.add(
                    new RiskAnalysisResponse(
                            finalRiskLevel,
                            finalRiskScore,
                            newExplanation
                    )
            );
        }

        // 5. Only hit PostgreSQL if at least one clause actually changed
        if (!clausesToUpdate.isEmpty()) {
            clauseRepository.saveAll(clausesToUpdate);
        }

        return new ContractAnalysisResponse(
                documentId,
                finalAnalyses
        );
    }
}