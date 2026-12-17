package com.example.backend_spring.repository;

import com.example.backend_spring.entity.DocumentRating;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DocumentRatingRepository extends JpaRepository<DocumentRating, Long> {

    Optional<DocumentRating> findByUserIdAndDocumentId(Long userId, Long documentId);

    List<DocumentRating> findByUserId(Long userId);

    List<DocumentRating> findByDocumentId(Long documentId);

    Long countByDocumentId(Long documentId);

    void deleteByDocumentId(Long documentId);

    @Query("SELECT AVG(r.rating) FROM DocumentRating r WHERE r.document.id = :documentId")
    Double getAverageRatingByDocumentId(Long documentId);

    @Query("SELECT r.document.id, AVG(r.rating), COUNT(r.id) FROM DocumentRating r GROUP BY r.document.id")
    List<Object[]> getDocumentRatingSummaries();

    @Query("SELECT DISTINCT r.user.id FROM DocumentRating r WHERE r.rating >= 4 AND r.document.id IN :documentIds AND (:excludeUserId IS NULL OR r.user.id <> :excludeUserId)")
    List<Long> findUserIdsWithPositiveRatings(@Param("documentIds") Collection<Long> documentIds, @Param("excludeUserId") Long excludeUserId);

    @Query("SELECT r FROM DocumentRating r WHERE r.rating >= 4 AND r.user.id IN :userIds")
    List<DocumentRating> findPositiveRatingsByUserIds(@Param("userIds") Collection<Long> userIds);
}