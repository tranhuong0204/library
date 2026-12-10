package com.example.backend_spring.service;

import com.example.backend_spring.dto.reading.ReadingHistoryResponse;
import com.example.backend_spring.dto.reading.ReadingProgressRequest;
import com.example.backend_spring.entity.Category;
import com.example.backend_spring.entity.Document;
import com.example.backend_spring.entity.ReadingHistory;
import com.example.backend_spring.entity.User;
import com.example.backend_spring.exception.BadRequestException;
import com.example.backend_spring.repository.DocumentRepository;
import com.example.backend_spring.repository.ReadingHistoryRepository;
import com.example.backend_spring.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class ReadingHistoryServiceTests {

    private ReadingHistoryRepository readingHistoryRepository;
    private DocumentRepository documentRepository;
    private UserRepository userRepository;
    private ReadingHistoryService readingHistoryService;

    private User user;
    private Document document;

    @BeforeEach
    void setUp() {
        readingHistoryRepository = mock(ReadingHistoryRepository.class);
        documentRepository = mock(DocumentRepository.class);
        userRepository = mock(UserRepository.class);
        readingHistoryService = new ReadingHistoryService(
                readingHistoryRepository,
                documentRepository,
                userRepository
        );

        user = User.builder()
                .id(7L)
                .username("reader")
                .build();

        Category category = Category.builder()
                .id(3L)
                .name("Khoa học máy tính")
                .build();

        document = Document.builder()
                .id(10L)
                .title("Lập trình Spring Boot")
                .author("Tác giả A")
                .fileUrl("/uploads/documents/spring.pdf")
                .fileType("pdf")
                .category(category)
                .build();

        when(userRepository.findByUsername("reader")).thenReturn(Optional.of(user));
        when(documentRepository.findById(10L)).thenReturn(Optional.of(document));
    }

    @Test
    void saveReadingProgressCreatesNewHistoryEntry() {
        when(readingHistoryRepository.findByUserIdAndDocumentId(7L, 10L)).thenReturn(Optional.empty());
        when(readingHistoryRepository.save(any(ReadingHistory.class))).thenAnswer(inv -> {
            ReadingHistory saved = inv.getArgument(0);
            saved.setId(100L);
            return saved;
        });

        ReadingHistoryResponse response = readingHistoryService.saveReadingProgress(
                10L,
                "reader",
                new ReadingProgressRequest(6, 24)
        );

        assertTrue(response.isExists());
        assertEquals(100L, response.getId());
        assertEquals(10L, response.getDocumentId());
        assertEquals(6, response.getLastPage());
        assertEquals(24, response.getTotalPages());
        assertEquals(25, response.getProgressPercent());
        assertNotNull(response.getLastReadAt());
    }

    @Test
    void saveReadingProgressUpdatesExistingEntryAndClampsLastPage() {
        ReadingHistory existing = ReadingHistory.builder()
                .id(55L)
                .user(user)
                .document(document)
                .lastPage(3)
                .totalPages(15)
                .lastReadAt(LocalDateTime.now().minusDays(1))
                .build();

        when(readingHistoryRepository.findByUserIdAndDocumentId(7L, 10L)).thenReturn(Optional.of(existing));
        when(readingHistoryRepository.save(any(ReadingHistory.class))).thenAnswer(inv -> inv.getArgument(0));

        ReadingHistoryResponse response = readingHistoryService.saveReadingProgress(
                10L,
                "reader",
                new ReadingProgressRequest(99, null)
        );

        assertEquals(55L, response.getId());
        assertEquals(15, response.getLastPage());
        assertEquals(15, response.getTotalPages());
        assertEquals(100, response.getProgressPercent());
        verify(readingHistoryRepository).save(existing);
    }

    @Test
    void saveReadingProgressRejectsInvalidLastPage() {
        assertThrows(
                BadRequestException.class,
                () -> readingHistoryService.saveReadingProgress(10L, "reader", new ReadingProgressRequest(0, 10))
        );
        assertThrows(
                BadRequestException.class,
                () -> readingHistoryService.saveReadingProgress(10L, "reader", new ReadingProgressRequest(null, 10))
        );
    }

    @Test
    void getReadingProgressReturnsUnreadDefaultsWhenNoHistoryExists() {
        when(readingHistoryRepository.findByUserIdAndDocumentId(7L, 10L)).thenReturn(Optional.empty());

        ReadingHistoryResponse response = readingHistoryService.getReadingProgress(10L, "reader");

        assertFalse(response.isExists());
        assertEquals(10L, response.getDocumentId());
        assertEquals(1, response.getLastPage());
        assertNull(response.getTotalPages());
        assertEquals(0, response.getProgressPercent());
    }

    @Test
    void getMyReadingHistoryReturnsOrderedListWithProgress() {
        Document doc2 = Document.builder().id(11L).title("AI Cơ bản").build();
        ReadingHistory newer = ReadingHistory.builder()
                .id(2L)
                .user(user)
                .document(doc2)
                .lastPage(10)
                .totalPages(20)
                .lastReadAt(LocalDateTime.now())
                .build();
        ReadingHistory older = ReadingHistory.builder()
                .id(1L)
                .user(user)
                .document(document)
                .lastPage(4)
                .totalPages(40)
                .lastReadAt(LocalDateTime.now().minusHours(3))
                .build();

        when(readingHistoryRepository.findByUserIdOrderByLastReadAtDesc(7L))
                .thenReturn(List.of(newer, older));

        List<ReadingHistoryResponse> list = readingHistoryService.getMyReadingHistory("reader");

        assertEquals(2, list.size());
        assertEquals(11L, list.get(0).getDocumentId());
        assertEquals(50, list.get(0).getProgressPercent());
        assertEquals(10L, list.get(1).getDocumentId());
        assertEquals(10, list.get(1).getProgressPercent());
    }

    @Test
    void removeReadingHistoryDeletesExistingRecord() {
        ReadingHistory existing = ReadingHistory.builder()
                .id(55L)
                .user(user)
                .document(document)
                .lastPage(3)
                .build();
        when(readingHistoryRepository.findByUserIdAndDocumentId(7L, 10L)).thenReturn(Optional.of(existing));

        var result = readingHistoryService.removeReadingHistory(10L, "reader");

        verify(readingHistoryRepository).delete(existing);
        assertEquals("Đã xóa khỏi lịch sử đọc", result.get("message"));
    }
}
