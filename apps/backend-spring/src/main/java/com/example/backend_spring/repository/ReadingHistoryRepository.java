package com.example.backend_spring.repository;

import com.example.backend_spring.entity.ReadingHistory;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ReadingHistoryRepository extends JpaRepository<ReadingHistory, Long> {

    @EntityGraph(attributePaths = {"document", "document.category"})
    List<ReadingHistory> findByUserIdOrderByLastReadAtDesc(Long userId);

    @EntityGraph(attributePaths = {"document", "document.category"})
    Optional<ReadingHistory> findByUserIdAndDocumentId(Long userId, Long documentId);

    List<ReadingHistory> findByDocumentId(Long documentId);

    void deleteByUserIdAndDocumentId(Long userId, Long documentId);

    @Query("SELECT DISTINCT h.user.id FROM ReadingHistory h WHERE h.document.id IN :documentIds AND (:excludeUserId IS NULL OR h.user.id <> :excludeUserId)")
    List<Long> findUserIdsByDocumentIds(@Param("documentIds") Collection<Long> documentIds, @Param("excludeUserId") Long excludeUserId);

    List<ReadingHistory> findByUserIdIn(Collection<Long> userIds);
}
