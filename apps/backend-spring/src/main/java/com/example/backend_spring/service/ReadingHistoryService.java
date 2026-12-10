package com.example.backend_spring.service;

import com.example.backend_spring.dto.reading.ReadingHistoryResponse;
import com.example.backend_spring.dto.reading.ReadingProgressRequest;
import com.example.backend_spring.entity.Category;
import com.example.backend_spring.entity.Document;
import com.example.backend_spring.entity.ReadingHistory;
import com.example.backend_spring.entity.User;
import com.example.backend_spring.exception.BadRequestException;
import com.example.backend_spring.exception.ResourceNotFoundException;
import com.example.backend_spring.repository.DocumentRepository;
import com.example.backend_spring.repository.ReadingHistoryRepository;
import com.example.backend_spring.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class ReadingHistoryService {

    private final ReadingHistoryRepository readingHistoryRepository;
    private final DocumentRepository documentRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<ReadingHistoryResponse> getMyReadingHistory(String username) {
        User user = getUserByUsername(username);
        return readingHistoryRepository.findByUserIdOrderByLastReadAtDesc(user.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ReadingHistoryResponse getReadingProgress(Long documentId, String username) {
        User user = getUserByUsername(username);
        Document document = getDocumentById(documentId);

        return readingHistoryRepository.findByUserIdAndDocumentId(user.getId(), documentId)
                .map(this::toResponse)
                .orElseGet(() -> toUnreadResponse(document));
    }

    @Transactional
    public ReadingHistoryResponse saveReadingProgress(
            Long documentId,
            String username,
            ReadingProgressRequest request
    ) {
        if (request == null || request.getLastPage() == null || request.getLastPage() < 1) {
            throw new BadRequestException("Trang đã đọc phải lớn hơn hoặc bằng 1");
        }
        if (request.getTotalPages() != null && request.getTotalPages() < 1) {
            throw new BadRequestException("Tổng số trang phải lớn hơn hoặc bằng 1");
        }

        User user = getUserByUsername(username);
        Document document = getDocumentById(documentId);

        ReadingHistory history = readingHistoryRepository
                .findByUserIdAndDocumentId(user.getId(), documentId)
                .orElseGet(() -> ReadingHistory.builder()
                        .user(user)
                        .document(document)
                        .lastPage(1)
                        .build());

        Integer effectiveTotalPages = request.getTotalPages() != null
                ? request.getTotalPages()
                : history.getTotalPages();

        int effectiveLastPage = request.getLastPage();
        if (effectiveTotalPages != null && effectiveLastPage > effectiveTotalPages) {
            effectiveLastPage = effectiveTotalPages;
        }

        history.setTotalPages(effectiveTotalPages);
        history.setLastPage(effectiveLastPage);
        history.setLastReadAt(LocalDateTime.now());

        ReadingHistory saved = readingHistoryRepository.save(history);
        return toResponse(saved);
    }

    @Transactional
    public Map<String, Object> removeReadingHistory(Long documentId, String username) {
        User user = getUserByUsername(username);
        readingHistoryRepository.findByUserIdAndDocumentId(user.getId(), documentId)
                .ifPresent(readingHistoryRepository::delete);

        return Map.of("message", "Đã xóa khỏi lịch sử đọc");
    }

    private User getUserByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
    }

    private Document getDocumentById(Long documentId) {
        return documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài liệu"));
    }

    private ReadingHistoryResponse toResponse(ReadingHistory history) {
        Document document = history.getDocument();
        Category category = document != null ? document.getCategory() : null;
        Integer lastPage = history.getLastPage() != null ? history.getLastPage() : 1;
        Integer totalPages = history.getTotalPages();

        return ReadingHistoryResponse.builder()
                .id(history.getId())
                .exists(true)
                .documentId(document != null ? document.getId() : null)
                .title(document != null ? document.getTitle() : null)
                .author(document != null ? document.getAuthor() : null)
                .coverUrl(document != null ? document.getCoverUrl() : null)
                .fileUrl(document != null ? document.getFileUrl() : null)
                .fileType(document != null ? document.getFileType() : null)
                .categoryId(category != null ? category.getId() : null)
                .categoryName(category != null ? category.getName() : null)
                .lastPage(lastPage)
                .totalPages(totalPages)
                .progressPercent(calculateProgressPercent(lastPage, totalPages))
                .lastReadAt(history.getLastReadAt())
                .createdAt(history.getCreatedAt())
                .updatedAt(history.getUpdatedAt())
                .build();
    }

    private ReadingHistoryResponse toUnreadResponse(Document document) {
        Category category = document.getCategory();
        return ReadingHistoryResponse.builder()
                .id(null)
                .exists(false)
                .documentId(document.getId())
                .title(document.getTitle())
                .author(document.getAuthor())
                .coverUrl(document.getCoverUrl())
                .fileUrl(document.getFileUrl())
                .fileType(document.getFileType())
                .categoryId(category != null ? category.getId() : null)
                .categoryName(category != null ? category.getName() : null)
                .lastPage(1)
                .totalPages(null)
                .progressPercent(0)
                .lastReadAt(null)
                .createdAt(null)
                .updatedAt(null)
                .build();
    }

    private int calculateProgressPercent(Integer lastPage, Integer totalPages) {
        if (lastPage == null || totalPages == null || totalPages <= 0) {
            return 0;
        }
        return Math.min(100, (int) Math.round((lastPage * 100.0) / totalPages));
    }
}
