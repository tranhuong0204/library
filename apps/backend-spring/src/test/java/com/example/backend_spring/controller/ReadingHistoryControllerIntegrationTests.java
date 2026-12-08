package com.example.backend_spring.controller;

import com.example.backend_spring.entity.Category;
import com.example.backend_spring.entity.Document;
import com.example.backend_spring.entity.User;
import com.example.backend_spring.enums.Role;
import com.example.backend_spring.repository.CategoryRepository;
import com.example.backend_spring.repository.DocumentRepository;
import com.example.backend_spring.repository.ReadingHistoryRepository;
import com.example.backend_spring.repository.UserRepository;
import com.example.backend_spring.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ReadingHistoryControllerIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private ReadingHistoryRepository readingHistoryRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private String userToken;
    private String adminToken;
    private String librarianToken;
    private Document document1;
    private Document document2;

    @BeforeEach
    void setUp() {
        User regularUser = userRepository.save(User.builder()
                .username("it_user")
                .email("it_user@libria.local")
                .password(passwordEncoder.encode("User@123456"))
                .fullName("IT User")
                .role(Role.USER)
                .active(true)
                .build());

        User adminUser = userRepository.save(User.builder()
                .username("it_admin")
                .email("it_admin@libria.local")
                .password(passwordEncoder.encode("User@123456"))
                .fullName("IT Admin")
                .role(Role.ADMIN)
                .active(true)
                .build());

        User librarianUser = userRepository.save(User.builder()
                .username("it_librarian")
                .email("it_librarian@libria.local")
                .password(passwordEncoder.encode("User@123456"))
                .fullName("IT Librarian")
                .role(Role.LIBRARIAN)
                .active(true)
                .build());

        userToken = jwtService.generateToken(regularUser);
        adminToken = jwtService.generateToken(adminUser);
        librarianToken = jwtService.generateToken(librarianUser);

        Category category = categoryRepository.save(Category.builder()
                .name("IT Integration Category")
                .description("Integration test category")
                .build());

        document1 = documentRepository.save(Document.builder()
                .title("Attention Is All You Need")
                .author("Ashish Vaswani")
                .fileUrl("https://arxiv.org/pdf/1706.03762.pdf")
                .fileType("application/pdf")
                .fileSize(2201300L)
                .viewCount(10)
                .approved(true)
                .category(category)
                .uploadedBy(adminUser)
                .build());

        document2 = documentRepository.save(Document.builder()
                .title("Spring Boot Guide")
                .author("Khoi Nguyen")
                .fileUrl("https://docs.spring.io/spring-boot/")
                .fileType("application/pdf")
                .fileSize(102400L)
                .viewCount(5)
                .approved(true)
                .category(category)
                .uploadedBy(librarianUser)
                .build());
    }

    @Test
    void userReadingHistoryLifecycleAndNoDownloadCountExposure() throws Exception {
        // Document detail omits downloadCount fields
        mockMvc.perform(get("/api/documents/" + document1.getId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Attention Is All You Need"))
                .andExpect(jsonPath("$.downloadCount").doesNotExist())
                .andExpect(jsonPath("$.DownloadCount").doesNotExist());

        // Unread document returns exists=false, lastPage=1
        mockMvc.perform(get("/api/reading-history/" + document1.getId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(false))
                .andExpect(jsonPath("$.lastPage").value(1));

        // Save page 7 of 28 -> 25%
        mockMvc.perform(put("/api/reading-history/" + document1.getId())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastPage\":7,\"totalPages\":28}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exists").value(true))
                .andExpect(jsonPath("$.lastPage").value(7))
                .andExpect(jsonPath("$.totalPages").value(28))
                .andExpect(jsonPath("$.progressPercent").value(25));

        // List reading history returns saved item
        mockMvc.perform(get("/api/reading-history")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].documentId").value(document1.getId()))
                .andExpect(jsonPath("$[0].lastPage").value(7));

        // Upsert clamps lastPage > totalPages without duplicating rows
        mockMvc.perform(put("/api/reading-history/" + document1.getId())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastPage\":99}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastPage").value(28))
                .andExpect(jsonPath("$.progressPercent").value(100));

        mockMvc.perform(get("/api/reading-history")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        // Delete reading history entry
        mockMvc.perform(delete("/api/reading-history/" + document1.getId())
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/reading-history")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // Regular user cannot access admin analytics
        mockMvc.perform(get("/api/analytics/dashboard")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminAnalyticsAndUsersEndpointsWorkWithoutDownloadMetrics() throws Exception {
        mockMvc.perform(get("/api/analytics/dashboard")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalDownloads").doesNotExist())
                .andExpect(jsonPath("$.counts.downloads").doesNotExist())
                .andExpect(jsonPath("$.trendingDocuments[0].downloadCount").doesNotExist())
                .andExpect(jsonPath("$.trendingDocuments[0].DownloadCount").doesNotExist());

        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }

    @Test
    void librarianPermissionsUserIsolationAndDocumentDeletionWithHistory() throws Exception {
        // Librarian is restricted from admin-only endpoints
        mockMvc.perform(get("/api/admin/users")
                        .header("Authorization", "Bearer " + librarianToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/analytics/dashboard")
                        .header("Authorization", "Bearer " + librarianToken))
                .andExpect(status().isForbidden());

        // User and librarian maintain isolated reading histories on the same document
        mockMvc.perform(put("/api/reading-history/" + document2.getId())
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastPage\":5,\"totalPages\":20}"))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/reading-history/" + document2.getId())
                        .header("Authorization", "Bearer " + librarianToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"lastPage\":3,\"totalPages\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lastPage").value(3))
                .andExpect(jsonPath("$.progressPercent").value(30));

        mockMvc.perform(get("/api/reading-history")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].lastPage").value(5));

        mockMvc.perform(get("/api/reading-history")
                        .header("Authorization", "Bearer " + librarianToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].lastPage").value(3));

        // Librarian can delete a document even when reading_histories rows reference it
        mockMvc.perform(delete("/api/documents/" + document2.getId())
                        .header("Authorization", "Bearer " + librarianToken))
                .andExpect(status().isOk());

        assertTrue(readingHistoryRepository.findByDocumentId(document2.getId()).isEmpty());
    }
}
