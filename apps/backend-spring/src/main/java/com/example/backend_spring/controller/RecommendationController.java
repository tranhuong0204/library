package com.example.backend_spring.controller;

import com.example.backend_spring.dto.recommendation.RecommendedDocumentResponse;
import com.example.backend_spring.service.RecommendationService;
import com.example.backend_spring.utils.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/recommendations")
@RequiredArgsConstructor
public class RecommendationController {

    private final RecommendationService recommendationService;

    @GetMapping("/for-you")
    public ResponseEntity<List<RecommendedDocumentResponse>> getPersonalRecommendations(
            @RequestParam(defaultValue = "8") int limit,
            @RequestParam(defaultValue = "true") boolean excludeInteracted
    ) {
        String username = SecurityUtils.getCurrentUsername();
        return ResponseEntity.ok(
                recommendationService.getPersonalRecommendations(username, limit, excludeInteracted)
        );
    }

    @GetMapping("/documents/{documentId}/related")
    public ResponseEntity<List<RecommendedDocumentResponse>> getRelatedDocuments(
            @PathVariable Long documentId,
            @RequestParam(defaultValue = "6") int limit
    ) {
        String username = SecurityUtils.getOptionalUsername();
        return ResponseEntity.ok(
                recommendationService.getRelatedDocuments(documentId, username, limit)
        );
    }

    @GetMapping("/trending")
    public ResponseEntity<List<RecommendedDocumentResponse>> getTrendingDocuments(
            @RequestParam(defaultValue = "8") int limit
    ) {
        return ResponseEntity.ok(recommendationService.getTrendingDocuments(limit));
    }
}
