package com.example.backend_spring.controller;

import com.example.backend_spring.dto.reading.ReadingProgressRequest;
import com.example.backend_spring.service.ReadingHistoryService;
import com.example.backend_spring.utils.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/reading-history")
@RequiredArgsConstructor
public class ReadingHistoryController {

    private final ReadingHistoryService readingHistoryService;

    @GetMapping
    public ResponseEntity<?> getMyReadingHistory() {
        String username = SecurityUtils.getCurrentUsername();
        return ResponseEntity.ok(readingHistoryService.getMyReadingHistory(username));
    }

    @GetMapping("/{documentId}")
    public ResponseEntity<?> getReadingProgress(@PathVariable Long documentId) {
        String username = SecurityUtils.getCurrentUsername();
        return ResponseEntity.ok(readingHistoryService.getReadingProgress(documentId, username));
    }

    @PutMapping("/{documentId}")
    public ResponseEntity<?> saveReadingProgress(
            @PathVariable Long documentId,
            @Valid @RequestBody ReadingProgressRequest request
    ) {
        String username = SecurityUtils.getCurrentUsername();
        return ResponseEntity.ok(readingHistoryService.saveReadingProgress(documentId, username, request));
    }

    @DeleteMapping("/{documentId}")
    public ResponseEntity<?> removeReadingHistory(@PathVariable Long documentId) {
        String username = SecurityUtils.getCurrentUsername();
        return ResponseEntity.ok(readingHistoryService.removeReadingHistory(documentId, username));
    }
}
