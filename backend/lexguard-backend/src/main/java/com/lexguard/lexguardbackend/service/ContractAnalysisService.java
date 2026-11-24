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
import java.util.Collections;
import java.util.List;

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

        List<RiskAnalysisResponse> aiAnalyses = new ArrayList<>(Collections.nCopies(clauses.size(), null));
        List<Integer> missIndices = new ArrayList<>();
        List<RiskAnalysisRequest> missRequests = new ArrayList<>();

        // 1. Check Redis first; only fetch RAG context for cache misses
        for (int i = 0; i < clauses.size(); i++) {
            Clause clause = clauses.get(i);
            RiskAnalysisResponse cached = geminiRiskAnalysisService.getCachedAnalysis(clause.getClauseText());

            if (cached != null) {
                aiAnalyses.set(i, cached);
                continue;
            }

            List<org.springframework.ai.document.Document> similarClauses =
                    clauseRetrievalService.findSimilarClauses(
                            clause.getClauseText(),
                            3,
                            clause.getId()
                    );

            String context = similarClauses.stream()
                    .map(org.springframework.ai.document.Document::getText)
                    .reduce("", (a, b) -> a + "\n\n" + b);

            missIndices.add(i);
            missRequests.add(new RiskAnalysisRequest(clause.getClauseText(), context));
        }

        // 2. Call Gemini in batches for all cache misses
        if (!missRequests.isEmpty()) {
            List<RiskAnalysisResponse> freshAnalyses = geminiRiskAnalysisService.analyzeClausesBatch(missRequests);
            for (int j = 0; j < missIndices.size(); j++) {
                aiAnalyses.set(missIndices.get(j), freshAnalyses.get(j));
            }
        }

        // 3. Calculate final risk scores and update each Clause entity
        List<RiskAnalysisResponse> finalAnalyses = new ArrayList<>(clauses.size());

        for (int i = 0; i < clauses.size(); i++) {
            Clause clause = clauses.get(i);
            RiskAnalysisResponse aiAnalysis = aiAnalyses.get(i);

            Integer finalRiskScore = riskScoringService.calculateRiskScore(
                    aiAnalysis.getRiskLevel(),
                    clause.getClauseText()
            );

            String finalRiskLevel = riskScoringService.determineRiskLevel(finalRiskScore);

            clause.setRiskScore(finalRiskScore.doubleValue());
            clause.setRiskLevel(finalRiskLevel);
            clause.setRiskExplanation(aiAnalysis.getExplanation());

            finalAnalyses.add(
                    new RiskAnalysisResponse(
                            finalRiskLevel,
                            finalRiskScore,
                            aiAnalysis.getExplanation()
                    )
            );
        }

        // 4. Batch save all clauses to PostgreSQL
        clauseRepository.saveAll(clauses);

        return new ContractAnalysisResponse(
                documentId,
                finalAnalyses
        );
    }
}