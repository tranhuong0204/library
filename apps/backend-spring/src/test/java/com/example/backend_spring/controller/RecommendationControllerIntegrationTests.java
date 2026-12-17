package com.example.backend_spring.controller;

import com.example.backend_spring.entity.Category;
import com.example.backend_spring.entity.Document;
import com.example.backend_spring.entity.DocumentFavorite;
import com.example.backend_spring.entity.User;
import com.example.backend_spring.enums.Role;
import com.example.backend_spring.repository.CategoryRepository;
import com.example.backend_spring.repository.DocumentFavoriteRepository;
import com.example.backend_spring.repository.DocumentRepository;
import com.example.backend_spring.repository.UserRepository;
import com.example.backend_spring.service.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RecommendationControllerIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CategoryRepository categoryRepository;

    @Autowired
    private DocumentRepository documentRepository;

    @Autowired
    private DocumentFavoriteRepository documentFavoriteRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtService jwtService;

    private String userToken;
    private Document seedDoc;
    private Document relatedDoc;

    @BeforeEach
    void setUp() {
        User reader = userRepository.save(User.builder()
                .username("rec_user")
                .email("rec_user@libria.local")
                .password(passwordEncoder.encode("User@123456"))
                .fullName("Recommendation User")
                .major("Khoa học dữ liệu")
                .role(Role.USER)
                .active(true)
                .build());

        userToken = jwtService.generateToken(reader);

        Category dataCat = categoryRepository.save(Category.builder()
                .name("Khoa học dữ liệu")
                .description("Data Science")
                .build());

        Category designCat = categoryRepository.save(Category.builder()
                .name("Thiết kế đồ họa")
                .description("Design")
                .build());

        seedDoc = documentRepository.save(Document.builder()
                .title("Phân tích dữ liệu Python")
                .author("Lê Minh")
                .description("Xử lý dữ liệu và thống kê")
                .fileUrl("/uploads/documents/python-data.pdf")
                .fileType("pdf")
                .viewCount(15)
                .approved(true)
                .status(Document.DocumentStatus.APPROVED)
                .category(dataCat)
                .uploadedBy(reader)
                .build());

        relatedDoc = documentRepository.save(Document.builder()
                .title("Machine Learning cho Khoa học dữ liệu")
                .author("Lê Minh")
                .description("Học máy ứng dụng trong phân tích dữ liệu")
                .fileUrl("/uploads/documents/ml-data.pdf")
                .fileType("pdf")
                .viewCount(10)
                .approved(true)
                .status(Document.DocumentStatus.APPROVED)
                .category(dataCat)
                .uploadedBy(reader)
                .build());

        documentRepository.save(Document.builder()
                .title("Nguyên lý thiết kế UI")
                .author("Phạm Hoa")
                .description("Màu sắc và bố cục")
                .fileUrl("/uploads/documents/ui.pdf")
                .fileType("pdf")
                .viewCount(50)
                .approved(true)
                .status(Document.DocumentStatus.APPROVED)
                .category(designCat)
                .uploadedBy(reader)
                .build());

        documentFavoriteRepository.save(DocumentFavorite.builder()
                .user(reader)
                .document(seedDoc)
                .build());
    }

    @Test
    void forYouRequiresAuthenticationAndReturnsPersonalizedRecommendations() throws Exception {
        mockMvc.perform(get("/api/recommendations/for-you"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/recommendations/for-you?limit=4")
                        .header("Authorization", "Bearer " + userToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(2))))
                .andExpect(jsonPath("$[0].id").value(relatedDoc.getId()))
                .andExpect(jsonPath("$[0].reason").isNotEmpty());
    }

    @Test
    void relatedDocumentsAndTrendingEndpointsReturnExpectedPayloads() throws Exception {
        mockMvc.perform(get("/api/recommendations/documents/" + seedDoc.getId() + "/related?limit=4"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(relatedDoc.getId()));

        mockMvc.perform(get("/api/recommendations/documents/999999/related"))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/recommendations/trending?limit=3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))));
    }
}
