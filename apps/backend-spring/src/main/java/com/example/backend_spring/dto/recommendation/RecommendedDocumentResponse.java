package com.example.backend_spring.dto.recommendation;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RecommendedDocumentResponse {

    private Long id;
    private Long DocumentID;

    private String title;
    private String Title;

    private String author;
    private String Author;

    private String description;
    private String Description;

    private String fileUrl;
    private String FileUrl;

    private String coverUrl;
    private String CoverUrl;

    private String fileType;
    private String FileType;

    private Long fileSize;
    private Long FileSize;

    private Integer viewCount;
    private Integer ViewCount;

    private Long categoryId;
    private Long CategoryID;

    private String categoryName;
    private String CategoryName;

    private String uploadedByName;
    private String UploadedByName;

    private LocalDateTime createdAt;
    private LocalDateTime CreatedAt;

    private Double score;
    private String reason;
    private List<String> reasons;
    private String source;

    private Double averageRating;
    private Long ratingCount;
}
