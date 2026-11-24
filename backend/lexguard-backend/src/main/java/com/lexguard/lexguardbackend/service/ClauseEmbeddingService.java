package com.lexguard.lexguardbackend.service;

import com.lexguard.lexguardbackend.entity.Clause;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ClauseEmbeddingService {

    private final ClauseVectorService clauseVectorService;

    public ClauseEmbeddingService(ClauseVectorService clauseVectorService) {
        this.clauseVectorService = clauseVectorService;
    }

    public void generateAndStoreEmbedding(Clause clause) {
        clauseVectorService.storeClauseEmbedding(clause);
    }

    public void generateAndStoreEmbeddings(List<Clause> clauses) {
        clauseVectorService.storeClauseEmbeddings(clauses);
    }
}