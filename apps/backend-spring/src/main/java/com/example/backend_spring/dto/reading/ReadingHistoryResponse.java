package com.example.backend_spring.dto.reading;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReadingHistoryResponse {

    private Long id;
    private boolean exists;

    private Long documentId;
    private String title;
    private String author;
    private String coverUrl;
    private String fileUrl;
    private String fileType;

    private Long categoryId;
    private String categoryName;

    private Integer lastPage;
    private Integer totalPages;
    private Integer progressPercent;

    private LocalDateTime lastReadAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
