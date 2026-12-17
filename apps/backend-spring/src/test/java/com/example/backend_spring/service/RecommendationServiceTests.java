package com.example.backend_spring.service;

import com.example.backend_spring.dto.recommendation.RecommendedDocumentResponse;
import com.example.backend_spring.entity.Category;
import com.example.backend_spring.entity.Document;
import com.example.backend_spring.entity.DocumentFavorite;
import com.example.backend_spring.entity.DocumentRating;
import com.example.backend_spring.entity.ReadingHistory;
import com.example.backend_spring.entity.User;
import com.example.backend_spring.exception.ResourceNotFoundException;
import com.example.backend_spring.repository.DocumentFavoriteRepository;
import com.example.backend_spring.repository.DocumentRatingRepository;
import com.example.backend_spring.repository.DocumentRepository;
import com.example.backend_spring.repository.ReadingHistoryRepository;
import com.example.backend_spring.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RecommendationServiceTests {

    private DocumentRepository documentRepository;
    private DocumentFavoriteRepository documentFavoriteRepository;
    private DocumentRatingRepository documentRatingRepository;
    private ReadingHistoryRepository readingHistoryRepository;
    private UserRepository userRepository;
    private AiService aiService;
    private RecommendationService recommendationService;

    private User user;
    private Category aiCategory;
    private Category literatureCategory;
    private Document docAiSeed;
    private Document docAiCandidate;
    private Document docLiterature;
    private Document docTakedown;

    @BeforeEach
    void setUp() {
        documentRepository = mock(DocumentRepository.class);
        documentFavoriteRepository = mock(DocumentFavoriteRepository.class);
        documentRatingRepository = mock(DocumentRatingRepository.class);
        readingHistoryRepository = mock(ReadingHistoryRepository.class);
        userRepository = mock(UserRepository.class);
        aiService = mock(AiService.class);

        recommendationService = new RecommendationService(
                documentRepository,
                documentFavoriteRepository,
                documentRatingRepository,
                readingHistoryRepository,
                userRepository,
                aiService
        );

        user = User.builder()
                .id(1L)
                .username("student")
                .major("Trí tuệ nhân tạo")
                .build();

        aiCategory = Category.builder().id(10L).name("Trí tuệ nhân tạo").build();
        literatureCategory = Category.builder().id(20L).name("Văn học").build();

        docAiSeed = Document.builder()
                .id(101L)
                .title("Nhập môn Học máy")
                .author("Nguyễn An")
                .description("Các thuật toán học máy cơ bản và mạng nơ-ron")
                .category(aiCategory)
                .approved(true)
                .status(Document.DocumentStatus.APPROVED)
                .viewCount(40)
                .createdAt(LocalDateTime.now().minusDays(3))
                .build();

        docAiCandidate = Document.builder()
                .id(102L)
                .title("Deep Learning Thực hành")
                .author("Nguyễn An")
                .description("Mạng nơ-ron sâu và trí tuệ nhân tạo ứng dụng")
                .category(aiCategory)
                .approved(true)
                .status(Document.DocumentStatus.APPROVED)
                .viewCount(12)
                .createdAt(LocalDateTime.now().minusDays(2))
                .build();

        docLiterature = Document.builder()
                .id(103L)
                .title("Tuyển tập Văn học hiện đại")
                .author("Trần Bình")
                .description("Phân tích tác phẩm văn học Việt Nam")
                .category(literatureCategory)
                .approved(true)
                .status(Document.DocumentStatus.APPROVED)
                .viewCount(100)
                .createdAt(LocalDateTime.now().minusDays(60))
                .build();

        docTakedown = Document.builder()
                .id(104L)
                .title("Tài liệu vi phạm bản quyền")
                .author("Nguyễn An")
                .category(aiCategory)
                .approved(true)
                .status(Document.DocumentStatus.TAKEDOWN)
                .viewCount(500)
                .createdAt(LocalDateTime.now())
                .build();

        when(userRepository.findByUsername("student")).thenReturn(Optional.of(user));
        when(documentRepository.findByApprovedTrueOrderByCreatedAtDesc())
                .thenReturn(List.of(docAiSeed, docAiCandidate, docLiterature, docTakedown));
        when(documentRatingRepository.getDocumentRatingSummaries()).thenReturn(List.of());
        when(aiService.getSemanticRecommendations(anyList(), any(), anyList(), anyInt()))
                .thenReturn(Map.of());
    }

    @Test
    void personalRecommendationsPrioritizeMajorCategoryAndExcludeTakedownAndInteracted() {
        when(documentFavoriteRepository.findByUserIdOrderByCreatedAtDesc(1L))
                .thenReturn(List.of(DocumentFavorite.builder().user(user).document(docAiSeed).build()));
        when(readingHistoryRepository.findByUserIdOrderByLastReadAtDesc(1L)).thenReturn(List.of());
        when(documentRatingRepository.findByUserId(1L)).thenReturn(List.of());

        List<RecommendedDocumentResponse> result =
                recommendationService.getPersonalRecommendations("student", 8, true);

        assertEquals(2, result.size());
        assertEquals(102L, result.get(0).getId());
        assertEquals(103L, result.get(1).getId());
        assertFalse(result.stream().anyMatch(doc -> doc.getId().equals(101L)));
        assertFalse(result.stream().anyMatch(doc -> doc.getId().equals(104L)));
        assertNotNull(result.get(0).getReason());
        assertFalse(result.get(0).getReasons().isEmpty());
    }

    @Test
    void personalRecommendationsFallbackGracefullyForColdStartUser() {
        User newUser = User.builder().id(2L).username("freshman").major("").build();
        when(userRepository.findByUsername("freshman")).thenReturn(Optional.of(newUser));
        when(documentFavoriteRepository.findByUserIdOrderByCreatedAtDesc(2L)).thenReturn(List.of());
        when(readingHistoryRepository.findByUserIdOrderByLastReadAtDesc(2L)).thenReturn(List.of());
        when(documentRatingRepository.findByUserId(2L)).thenReturn(List.of());

        List<Object[]> summaries = new ArrayList<>();
        summaries.add(new Object[]{102L, 4.9, 10L});
        when(documentRatingRepository.getDocumentRatingSummaries()).thenReturn(summaries);

        List<RecommendedDocumentResponse> result =
                recommendationService.getPersonalRecommendations("freshman", 5, true);

        assertEquals(3, result.size());
        assertEquals("POPULAR", result.get(0).getSource());
        assertFalse(result.stream().anyMatch(doc -> doc.getId().equals(104L)));
    }

    @Test
    void personalRecommendationsIncorporateAiSemanticScoresWhenAvailable() {
        User neutralUser = User.builder().id(3L).username("semantic").major("").build();
        when(userRepository.findByUsername("semantic")).thenReturn(Optional.of(neutralUser));
        when(documentFavoriteRepository.findByUserIdOrderByCreatedAtDesc(3L))
                .thenReturn(List.of(DocumentFavorite.builder().user(neutralUser).document(docAiSeed).build()));
        when(readingHistoryRepository.findByUserIdOrderByLastReadAtDesc(3L)).thenReturn(List.of());
        when(documentRatingRepository.findByUserId(3L)).thenReturn(List.of());
        when(aiService.getSemanticRecommendations(anyList(), any(), anyList(), anyInt()))
                .thenReturn(Map.of(103L, 0.95));

        List<RecommendedDocumentResponse> result =
                recommendationService.getPersonalRecommendations("semantic", 5, true);

        RecommendedDocumentResponse lit = result.stream()
                .filter(d -> d.getId().equals(103L))
                .findFirst()
                .orElseThrow();
        assertEquals("HYBRID_AI", lit.getSource());
        assertTrue(lit.getReasons().contains("Nội dung tương đồng với tài liệu bạn quan tâm"));
    }

    @Test
    void relatedDocumentsExcludeTargetAndRankSameCategoryHigher() {
        when(documentRepository.findById(101L)).thenReturn(Optional.of(docAiSeed));
        when(readingHistoryRepository.findByDocumentId(101L)).thenReturn(List.of());

        List<RecommendedDocumentResponse> related =
                recommendationService.getRelatedDocuments(101L, "student", 4);

        assertEquals(2, related.size());
        assertEquals(102L, related.get(0).getId());
        assertFalse(related.stream().anyMatch(d -> d.getId().equals(101L)));
        assertFalse(related.stream().anyMatch(d -> d.getId().equals(104L)));
    }

    @Test
    void relatedDocumentsThrowsWhenTargetMissing() {
        when(documentRepository.findById(999L)).thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> recommendationService.getRelatedDocuments(999L, "student", 4)
        );
    }

    @Test
    void dislikedDocumentsAreExcludedFromPersonalRecommendations() {
        when(documentFavoriteRepository.findByUserIdOrderByCreatedAtDesc(1L)).thenReturn(List.of());
        when(readingHistoryRepository.findByUserIdOrderByLastReadAtDesc(1L)).thenReturn(List.of());
        when(documentRatingRepository.findByUserId(1L))
                .thenReturn(List.of(DocumentRating.builder().user(user).document(docLiterature).rating(1).build()));

        List<RecommendedDocumentResponse> result =
                recommendationService.getPersonalRecommendations("student", 8, false);

        assertFalse(result.stream().anyMatch(d -> d.getId().equals(103L)));
    }
}
