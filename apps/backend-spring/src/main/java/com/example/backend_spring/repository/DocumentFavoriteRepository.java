package com.example.backend_spring.repository;

import com.example.backend_spring.entity.DocumentFavorite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface DocumentFavoriteRepository extends JpaRepository<DocumentFavorite, Long> {

    List<DocumentFavorite> findByUserIdOrderByCreatedAtDesc(Long userId);

    boolean existsByUserIdAndDocumentId(Long userId, Long documentId);

    Optional<DocumentFavorite> findByUserIdAndDocumentId(Long userId, Long documentId);

    List<DocumentFavorite> findByDocumentId(Long documentId);

    @Query("SELECT DISTINCT f.user.id FROM DocumentFavorite f WHERE f.document.id IN :documentIds AND (:excludeUserId IS NULL OR f.user.id <> :excludeUserId)")
    List<Long> findUserIdsByDocumentIds(@Param("documentIds") Collection<Long> documentIds, @Param("excludeUserId") Long excludeUserId);

    List<DocumentFavorite> findByUserIdIn(Collection<Long> userIds);
}