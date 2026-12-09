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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecommendationService {

    private static final int DEFAULT_LIMIT = 8;
    private static final int MAX_LIMIT = 24;
    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Set<String> STOPWORDS = Set.of(
            "va", "cua", "cho", "ve", "trong", "cac", "mot", "nhung", "duoc", "khong",
            "giao", "trinh", "tai", "lieu", "sach", "hoc", "tap", "co", "ban", "nang",
            "cao", "phan", "tich", "ung", "dung", "he", "thong", "the", "and", "for",
            "with", "from", "that", "this", "into", "guide", "introduction"
    );

    private final DocumentRepository documentRepository;
    private final DocumentFavoriteRepository documentFavoriteRepository;
    private final DocumentRatingRepository documentRatingRepository;
    private final ReadingHistoryRepository readingHistoryRepository;
    private final UserRepository userRepository;
    private final AiService aiService;

    public List<RecommendedDocumentResponse> getPersonalRecommendations(
            String username,
            int limit,
            boolean excludeInteracted
    ) {
        int resolvedLimit = clampLimit(limit);
        User user = getUserByUsername(username);
        List<Document> candidates = loadRecommendableDocuments();
        if (candidates.isEmpty()) {
            return List.of();
        }

        List<DocumentFavorite> favorites = documentFavoriteRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
        List<ReadingHistory> histories = readingHistoryRepository.findByUserIdOrderByLastReadAtDesc(user.getId());
        List<DocumentRating> ratings = documentRatingRepository.findByUserId(user.getId());

        UserSignalProfile profile = buildUserSignalProfile(user, favorites, histories, ratings);
        Map<Long, RatingSummary> ratingSummaries = loadRatingSummaries();

        Map<Long, Double> collaborativeScores = computeCoOccurrenceScores(profile.seedDocumentIds(), user.getId());
        Map<Long, Double> semanticScores = aiService.getSemanticRecommendations(
                profile.seedDocumentIds(),
                user.getMajor(),
                new ArrayList<>(profile.excludedDocumentIds()),
                Math.max(resolvedLimit * 2, 12)
        );

        boolean hasPersonalSignals = !profile.categoryWeights().isEmpty()
                || !profile.authorWeights().isEmpty()
                || !profile.majorTokens().isEmpty()
                || !profile.seedTokens().isEmpty()
                || !collaborativeScores.isEmpty()
                || !semanticScores.isEmpty();

        List<ScoredDocument> scored = new ArrayList<>();
        for (Document doc : candidates) {
            Long docId = doc.getId();
            if (docId == null || profile.dislikedDocumentIds().contains(docId)) {
                continue;
            }
            if (excludeInteracted && profile.interactedDocumentIds().contains(docId)) {
                continue;
            }

            ScoredDocument entry = scorePersonalCandidate(
                    doc,
                    profile,
                    ratingSummaries.getOrDefault(docId, RatingSummary.EMPTY),
                    collaborativeScores.getOrDefault(docId, 0.0),
                    semanticScores.getOrDefault(docId, 0.0),
                    hasPersonalSignals
            );
            scored.add(entry);
        }

        scored.sort(Comparator
                .comparingDouble(ScoredDocument::score).reversed()
                .thenComparing(entry -> entry.document().getCreatedAt(), Comparator.nullsLast(Comparator.reverseOrder())));

        List<ScoredDocument> selected = selectDiverseTop(scored, resolvedLimit);
        return selected.stream()
                .map(entry -> toResponse(entry, ratingSummaries.getOrDefault(entry.document().getId(), RatingSummary.EMPTY)))
                .toList();
    }

    public List<RecommendedDocumentResponse> getRelatedDocuments(
            Long documentId,
            String username,
            int limit
    ) {
        int resolvedLimit = clampLimit(limit);
        Document target = documentRepository.findById(documentId)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy tài liệu"));

        Long currentUserId = null;
        if (username != null && !username.isBlank()) {
            currentUserId = userRepository.findByUsername(username).map(User::getId).orElse(null);
        }

        List<Document> candidates = loadRecommendableDocuments().stream()
                .filter(doc -> doc.getId() != null && !doc.getId().equals(documentId))
                .toList();
        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<Long, RatingSummary> ratingSummaries = loadRatingSummaries();
        Map<Long, Double> collaborativeScores = computeCoOccurrenceScores(List.of(documentId), currentUserId);
        Map<Long, Double> semanticScores = aiService.getSemanticRecommendations(
                List.of(documentId),
                buildDocumentSearchText(target),
                List.of(documentId),
                Math.max(resolvedLimit * 2, 8)
        );

        Long targetCategoryId = target.getCategory() != null ? target.getCategory().getId() : null;
        String targetAuthor = normalizeText(target.getAuthor());
        Set<String> targetTokens = tokenize(buildDocumentSearchText(target));

        List<ScoredDocument> scored = new ArrayList<>();
        for (Document doc : candidates) {
            Long docId = doc.getId();
            ScoredDocument entry = scoreRelatedCandidate(
                    doc,
                    targetCategoryId,
                    targetAuthor,
                    targetTokens,
                    ratingSummaries.getOrDefault(docId, RatingSummary.EMPTY),
                    collaborativeScores.getOrDefault(docId, 0.0),
                    semanticScores.getOrDefault(docId, 0.0)
            );
            scored.add(entry);
        }

        scored.sort(Comparator
                .comparingDouble(ScoredDocument::score).reversed()
                .thenComparing(entry -> entry.document().getCreatedAt(), Comparator.nullsLast(Comparator.reverseOrder())));

        return scored.stream()
                .limit(resolvedLimit)
                .map(entry -> toResponse(entry, ratingSummaries.getOrDefault(entry.document().getId(), RatingSummary.EMPTY)))
                .toList();
    }

    public List<RecommendedDocumentResponse> getTrendingDocuments(int limit) {
        int resolvedLimit = clampLimit(limit);
        List<Document> candidates = loadRecommendableDocuments();
        if (candidates.isEmpty()) {
            return List.of();
        }

        Map<Long, RatingSummary> ratingSummaries = loadRatingSummaries();
        List<ScoredDocument> scored = new ArrayList<>();

        for (Document doc : candidates) {
            RatingSummary summary = ratingSummaries.getOrDefault(doc.getId(), RatingSummary.EMPTY);
            double score = computePopularityPrior(doc, summary);
            List<String> reasons = new ArrayList<>();
            if (summary.count() > 0 && summary.average() >= 4.0) {
                reasons.add("Được đánh giá cao");
            }
            if (doc.getViewCount() != null && doc.getViewCount() > 0) {
                reasons.add("Được đọc nhiều");
            }
            if (reasons.isEmpty()) {
                reasons.add("Tài liệu mới nổi bật");
            }
            scored.add(new ScoredDocument(doc, roundScore(score), reasons, "POPULAR"));
        }

        scored.sort(Comparator
                .comparingDouble(ScoredDocument::score).reversed()
                .thenComparing(entry -> entry.document().getCreatedAt(), Comparator.nullsLast(Comparator.reverseOrder())));

        return scored.stream()
                .limit(resolvedLimit)
                .map(entry -> toResponse(entry, ratingSummaries.getOrDefault(entry.document().getId(), RatingSummary.EMPTY)))
                .toList();
    }

    private UserSignalProfile buildUserSignalProfile(
            User user,
            List<DocumentFavorite> favorites,
            List<ReadingHistory> histories,
            List<DocumentRating> ratings
    ) {
        Map<Long, Double> categoryWeights = new HashMap<>();
        Map<String, Double> authorWeights = new HashMap<>();
        Set<Long> interactedIds = new HashSet<>();
        Set<Long> dislikedIds = new HashSet<>();
        LinkedHashSet<Long> seedIds = new LinkedHashSet<>();
        Set<String> seedTokens = new HashSet<>();

        for (DocumentFavorite fav : favorites) {
            Document doc = fav.getDocument();
            if (doc == null || doc.getId() == null) {
                continue;
            }
            interactedIds.add(doc.getId());
            if (seedIds.size() < 6) {
                seedIds.add(doc.getId());
            }
            addDocumentSignals(doc, 3.0, 2.5, categoryWeights, authorWeights, seedTokens);
        }

        for (DocumentRating rating : ratings) {
            Document doc = rating.getDocument();
            if (doc == null || doc.getId() == null || rating.getRating() == null) {
                continue;
            }
            interactedIds.add(doc.getId());
            int stars = rating.getRating();
            if (stars >= 4) {
                if (seedIds.size() < 6) {
                    seedIds.add(doc.getId());
                }
                addDocumentSignals(doc, stars - 1.5, stars - 2.0, categoryWeights, authorWeights, seedTokens);
            } else if (stars <= 2) {
                dislikedIds.add(doc.getId());
                addDocumentSignals(doc, -1.5, -1.5, categoryWeights, authorWeights, null);
            }
        }

        LocalDateTime now = LocalDateTime.now();
        for (ReadingHistory history : histories) {
            Document doc = history.getDocument();
            if (doc == null || doc.getId() == null) {
                continue;
            }
            interactedIds.add(doc.getId());
            if (dislikedIds.contains(doc.getId())) {
                continue;
            }
            if (seedIds.size() < 6) {
                seedIds.add(doc.getId());
            }
            double recencyBoost = 0.0;
            if (history.getLastReadAt() != null) {
                long days = Math.max(0, Duration.between(history.getLastReadAt(), now).toDays());
                if (days <= 14) {
                    recencyBoost = 1.0;
                }
            }
            double progressBoost = 0.0;
            if (history.getTotalPages() != null && history.getTotalPages() > 0 && history.getLastPage() != null) {
                double ratio = (double) history.getLastPage() / history.getTotalPages();
                if (ratio >= 0.3) {
                    progressBoost = 0.5;
                }
            }
            addDocumentSignals(doc, 1.5 + recencyBoost + progressBoost, 1.0, categoryWeights, authorWeights, seedTokens);
        }

        Set<String> majorTokens = tokenize(user.getMajor());
        Set<Long> excludedIds = new HashSet<>(interactedIds);
        excludedIds.addAll(dislikedIds);

        return new UserSignalProfile(
                user.getMajor() != null ? user.getMajor().trim() : "",
                majorTokens,
                categoryWeights,
                authorWeights,
                seedTokens,
                new ArrayList<>(seedIds),
                interactedIds,
                dislikedIds,
                excludedIds
        );
    }

    private void addDocumentSignals(
            Document doc,
            double catDelta,
            double authorDelta,
            Map<Long, Double> categoryWeights,
            Map<String, Double> authorWeights,
            Set<String> seedTokens
    ) {
        if (doc.getCategory() != null && doc.getCategory().getId() != null) {
            categoryWeights.merge(doc.getCategory().getId(), catDelta, Double::sum);
        }
        String normAuthor = normalizeText(doc.getAuthor());
        if (!normAuthor.isBlank()) {
            authorWeights.merge(normAuthor, authorDelta, Double::sum);
        }
        if (seedTokens != null) {
            seedTokens.addAll(tokenize(buildDocumentSearchText(doc)));
        }
    }

    private ScoredDocument scorePersonalCandidate(
            Document doc,
            UserSignalProfile profile,
            RatingSummary ratingSummary,
            double collaborativeScore,
            double semanticScore,
            boolean hasPersonalSignals
    ) {
        double score = 0.0;
        List<ReasonScore> reasons = new ArrayList<>();

        Long categoryId = doc.getCategory() != null ? doc.getCategory().getId() : null;
        String categoryName = doc.getCategory() != null ? doc.getCategory().getName() : null;
        String normAuthor = normalizeText(doc.getAuthor());

        // 1. Major alignment
        if (!profile.majorTokens().isEmpty()) {
            Set<String> docTokens = tokenize(buildDocumentSearchText(doc));
            int overlap = countTokenOverlap(profile.majorTokens(), docTokens);
            if (overlap > 0) {
                double majorScore = Math.min(4.5, overlap * 2.0);
                score += majorScore;
                reasons.add(new ReasonScore("Phù hợp chuyên ngành " + profile.major(), majorScore));
            }
        }

        // 2. Category affinity
        if (categoryId != null) {
            double catWeight = profile.categoryWeights().getOrDefault(categoryId, 0.0);
            if (catWeight != 0.0) {
                double bounded = Math.max(-3.0, Math.min(5.0, catWeight));
                score += bounded;
                if (bounded > 0.5 && categoryName != null && !categoryName.isBlank()) {
                    reasons.add(new ReasonScore("Cùng danh mục " + categoryName, bounded));
                }
            }
        }

        // 3. Author affinity
        if (!normAuthor.isBlank()) {
            double authorWeight = profile.authorWeights().getOrDefault(normAuthor, 0.0);
            if (authorWeight != 0.0) {
                double bounded = Math.max(-2.0, Math.min(3.5, authorWeight));
                score += bounded;
                if (bounded > 0.5 && doc.getAuthor() != null && !doc.getAuthor().isBlank()) {
                    reasons.add(new ReasonScore("Cùng tác giả " + doc.getAuthor(), bounded));
                }
            }
        }

        // 4. Content token overlap with liked/read documents
        if (!profile.seedTokens().isEmpty()) {
            Set<String> docTokens = tokenize(buildDocumentSearchText(doc));
            int overlap = countTokenOverlap(profile.seedTokens(), docTokens);
            if (overlap > 0) {
                double keywordScore = Math.min(3.0, overlap * 0.75);
                score += keywordScore;
                reasons.add(new ReasonScore("Chủ đề gần với tài liệu bạn đã đọc", keywordScore));
            }
        }

        // 5. Collaborative filtering
        if (collaborativeScore > 0) {
            double cfPoints = Math.min(5.0, collaborativeScore);
            score += cfPoints;
            reasons.add(new ReasonScore("Độc giả có sở thích tương tự cũng đọc", cfPoints));
        }

        // 6. Optional AI semantic similarity
        if (semanticScore > 0) {
            double aiPoints = Math.min(4.5, semanticScore * 4.5);
            score += aiPoints;
            reasons.add(new ReasonScore("Nội dung tương đồng với tài liệu bạn quan tâm", aiPoints));
        }

        // 7. Popularity & quality prior
        double prior = computePopularityPrior(doc, ratingSummary);
        score += prior;
        if (ratingSummary.count() > 0 && ratingSummary.average() >= 4.0) {
            reasons.add(new ReasonScore("Được đánh giá cao", prior));
        } else if (doc.getViewCount() != null && doc.getViewCount() >= 5) {
            reasons.add(new ReasonScore("Tài liệu phổ biến", prior * 0.8));
        }

        if (reasons.isEmpty()) {
            reasons.add(new ReasonScore("Đề xuất nổi bật trong thư viện", 0.5));
        }

        List<String> orderedReasons = reasons.stream()
                .sorted(Comparator.comparingDouble(ReasonScore::weight).reversed())
                .map(ReasonScore::label)
                .distinct()
                .limit(2)
                .toList();

        String source = semanticScore > 0
                ? "HYBRID_AI"
                : (hasPersonalSignals ? "HYBRID" : "POPULAR");

        return new ScoredDocument(doc, roundScore(score), orderedReasons, source);
    }

    private ScoredDocument scoreRelatedCandidate(
            Document doc,
            Long targetCategoryId,
            String targetAuthor,
            Set<String> targetTokens,
            RatingSummary ratingSummary,
            double collaborativeScore,
            double semanticScore
    ) {
        double score = 0.0;
        List<ReasonScore> reasons = new ArrayList<>();

        Long docCategoryId = doc.getCategory() != null ? doc.getCategory().getId() : null;
        String docCategoryName = doc.getCategory() != null ? doc.getCategory().getName() : null;
        if (targetCategoryId != null && targetCategoryId.equals(docCategoryId)) {
            score += 3.5;
            if (docCategoryName != null && !docCategoryName.isBlank()) {
                reasons.add(new ReasonScore("Cùng danh mục " + docCategoryName, 3.5));
            }
        }

        String docAuthor = normalizeText(doc.getAuthor());
        if (!targetAuthor.isBlank() && targetAuthor.equals(docAuthor)) {
            score += 3.0;
            reasons.add(new ReasonScore("Cùng tác giả " + doc.getAuthor(), 3.0));
        }

        if (!targetTokens.isEmpty()) {
            Set<String> docTokens = tokenize(buildDocumentSearchText(doc));
            int overlap = countTokenOverlap(targetTokens, docTokens);
            if (overlap > 0) {
                double kwScore = Math.min(4.0, overlap * 1.1);
                score += kwScore;
                reasons.add(new ReasonScore("Chủ đề liên quan", kwScore));
            }
        }

        if (collaborativeScore > 0) {
            double cfPoints = Math.min(4.0, collaborativeScore);
            score += cfPoints;
            reasons.add(new ReasonScore("Người đọc tài liệu này cũng xem", cfPoints));
        }

        if (semanticScore > 0) {
            double aiPoints = Math.min(4.5, semanticScore * 4.5);
            score += aiPoints;
            reasons.add(new ReasonScore("Nội dung tương đồng", aiPoints));
        }

        double prior = Math.min(1.5, computePopularityPrior(doc, ratingSummary) * 0.5);
        score += prior;

        if (reasons.isEmpty()) {
            reasons.add(new ReasonScore("Tài liệu gợi ý thêm", 0.5));
        }

        List<String> orderedReasons = reasons.stream()
                .sorted(Comparator.comparingDouble(ReasonScore::weight).reversed())
                .map(ReasonScore::label)
                .distinct()
                .limit(2)
                .toList();

        String source = semanticScore > 0 ? "HYBRID_AI" : "RELATED";
        return new ScoredDocument(doc, roundScore(score), orderedReasons, source);
    }

    private Map<Long, Double> computeCoOccurrenceScores(Collection<Long> seedDocumentIds, Long excludeUserId) {
        if (seedDocumentIds == null || seedDocumentIds.isEmpty()) {
            return Map.of();
        }

        Set<Long> peerUserIds = new HashSet<>();
        peerUserIds.addAll(documentFavoriteRepository.findUserIdsByDocumentIds(seedDocumentIds, excludeUserId));
        peerUserIds.addAll(documentRatingRepository.findUserIdsWithPositiveRatings(seedDocumentIds, excludeUserId));
        peerUserIds.addAll(readingHistoryRepository.findUserIdsByDocumentIds(seedDocumentIds, excludeUserId));

        if (peerUserIds.isEmpty()) {
            return Map.of();
        }

        // Keep peer pool bounded for predictable query cost
        List<Long> boundedPeers = peerUserIds.stream().limit(100).toList();
        Set<Long> seedSet = new HashSet<>(seedDocumentIds);
        Map<Long, Double> scores = new HashMap<>();

        for (DocumentFavorite fav : documentFavoriteRepository.findByUserIdIn(boundedPeers)) {
            if (fav.getDocument() != null && fav.getDocument().getId() != null && !seedSet.contains(fav.getDocument().getId())) {
                scores.merge(fav.getDocument().getId(), 1.8, Double::sum);
            }
        }
        for (DocumentRating rating : documentRatingRepository.findPositiveRatingsByUserIds(boundedPeers)) {
            if (rating.getDocument() != null && rating.getDocument().getId() != null && !seedSet.contains(rating.getDocument().getId())) {
                scores.merge(rating.getDocument().getId(), 1.6, Double::sum);
            }
        }
        for (ReadingHistory history : readingHistoryRepository.findByUserIdIn(boundedPeers)) {
            if (history.getDocument() != null && history.getDocument().getId() != null && !seedSet.contains(history.getDocument().getId())) {
                scores.merge(history.getDocument().getId(), 0.9, Double::sum);
            }
        }

        return scores;
    }

    private List<ScoredDocument> selectDiverseTop(List<ScoredDocument> sortedCandidates, int limit) {
        if (sortedCandidates.size() <= 1 || limit <= 1) {
            return sortedCandidates.stream().limit(limit).toList();
        }

        List<ScoredDocument> pool = new ArrayList<>(sortedCandidates);
        List<ScoredDocument> selected = new ArrayList<>();
        Map<Long, Integer> categoryCounts = new HashMap<>();

        while (selected.size() < limit && !pool.isEmpty()) {
            int bestIndex = 0;
            double bestAdjustedScore = Double.NEGATIVE_INFINITY;

            for (int i = 0; i < pool.size(); i++) {
                ScoredDocument candidate = pool.get(i);
                Long catId = candidate.document().getCategory() != null
                        ? candidate.document().getCategory().getId()
                        : null;
                int count = catId != null ? categoryCounts.getOrDefault(catId, 0) : 0;
                double adjusted = candidate.score() - (count * 0.85);
                if (adjusted > bestAdjustedScore) {
                    bestAdjustedScore = adjusted;
                    bestIndex = i;
                }
            }

            ScoredDocument picked = pool.remove(bestIndex);
            selected.add(picked);
            Long pickedCatId = picked.document().getCategory() != null
                    ? picked.document().getCategory().getId()
                    : null;
            if (pickedCatId != null) {
                categoryCounts.merge(pickedCatId, 1, Integer::sum);
            }
        }

        return selected;
    }

    private double computePopularityPrior(Document doc, RatingSummary ratingSummary) {
        double ratingPoints = ratingSummary.count() > 0
                ? (ratingSummary.average() / 5.0) * Math.min(2.5, Math.log1p(ratingSummary.count()) * 1.4)
                : 0.0;
        int views = doc.getViewCount() != null ? Math.max(0, doc.getViewCount()) : 0;
        double viewPoints = Math.min(2.0, Math.log1p(views) * 0.45);

        double recencyPoints = 0.0;
        if (doc.getCreatedAt() != null) {
            long ageDays = Math.max(0, Duration.between(doc.getCreatedAt(), LocalDateTime.now()).toDays());
            if (ageDays <= 30) {
                recencyPoints = 0.5;
            }
        }

        return ratingPoints + viewPoints + recencyPoints;
    }

    private Map<Long, RatingSummary> loadRatingSummaries() {
        Map<Long, RatingSummary> map = new HashMap<>();
        for (Object[] row : documentRatingRepository.getDocumentRatingSummaries()) {
            if (row == null || row.length < 3 || row[0] == null) {
                continue;
            }
            Long docId = ((Number) row[0]).longValue();
            double avg = row[1] != null ? ((Number) row[1]).doubleValue() : 0.0;
            long count = row[2] != null ? ((Number) row[2]).longValue() : 0L;
            map.put(docId, new RatingSummary(Math.round(avg * 10.0) / 10.0, count));
        }
        return map;
    }

    private List<Document> loadRecommendableDocuments() {
        return documentRepository.findByApprovedTrueOrderByCreatedAtDesc()
                .stream()
                .filter(this::isRecommendable)
                .toList();
    }

    private boolean isRecommendable(Document document) {
        if (document == null || !Boolean.TRUE.equals(document.getApproved())) {
            return false;
        }
        return document.getStatus() == null || document.getStatus() == Document.DocumentStatus.APPROVED;
    }

    private User getUserByUsername(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy người dùng"));
    }

    private int clampLimit(int limit) {
        if (limit <= 0) {
            return DEFAULT_LIMIT;
        }
        return Math.min(limit, MAX_LIMIT);
    }

    private String buildDocumentSearchText(Document doc) {
        String categoryName = doc.getCategory() != null && doc.getCategory().getName() != null
                ? doc.getCategory().getName()
                : "";
        return (doc.getTitle() == null ? "" : doc.getTitle()) + " "
                + categoryName + " "
                + (doc.getDescription() == null ? "" : doc.getDescription());
    }

    private static String normalizeText(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String normalized = Normalizer.normalize(text.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        normalized = DIACRITICS_PATTERN.matcher(normalized).replaceAll("");
        return normalized.replace('đ', 'd').replace('Đ', 'd');
    }

    private static Set<String> tokenize(String text) {
        String normalized = normalizeText(text);
        if (normalized.isBlank()) {
            return Set.of();
        }
        String[] rawTokens = normalized.replaceAll("[^a-z0-9+#]+", " ").trim().split("\\s+");
        Set<String> tokens = new HashSet<>();
        Arrays.stream(rawTokens)
                .filter(token -> token.length() >= 2 && !STOPWORDS.contains(token))
                .forEach(tokens::add);
        return tokens;
    }

    private static int countTokenOverlap(Set<String> a, Set<String> b) {
        if (a.isEmpty() || b.isEmpty()) {
            return 0;
        }
        int matches = 0;
        for (String token : a) {
            if (b.contains(token)) {
                matches++;
            }
        }
        return matches;
    }

    private static double roundScore(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private RecommendedDocumentResponse toResponse(ScoredDocument entry, RatingSummary ratingSummary) {
        Document document = entry.document();
        Long categoryId = document.getCategory() != null ? document.getCategory().getId() : null;
        String categoryName = document.getCategory() != null ? document.getCategory().getName() : null;
        String uploadedByName = document.getUploadedBy() != null ? document.getUploadedBy().getFullName() : null;
        String primaryReason = entry.reasons().isEmpty() ? "Đề xuất cho bạn" : entry.reasons().get(0);

        return RecommendedDocumentResponse.builder()
                .id(document.getId())
                .DocumentID(document.getId())
                .title(document.getTitle())
                .Title(document.getTitle())
                .author(document.getAuthor())
                .Author(document.getAuthor())
                .description(document.getDescription())
                .Description(document.getDescription())
                .fileUrl(document.getFileUrl())
                .FileUrl(document.getFileUrl())
                .coverUrl(document.getCoverUrl())
                .CoverUrl(document.getCoverUrl())
                .fileType(document.getFileType())
                .FileType(document.getFileType())
                .fileSize(document.getFileSize())
                .FileSize(document.getFileSize())
                .viewCount(document.getViewCount())
                .ViewCount(document.getViewCount())
                .categoryId(categoryId)
                .CategoryID(categoryId)
                .categoryName(categoryName)
                .CategoryName(categoryName)
                .uploadedByName(uploadedByName)
                .UploadedByName(uploadedByName)
                .createdAt(document.getCreatedAt())
                .CreatedAt(document.getCreatedAt())
                .score(entry.score())
                .reason(primaryReason)
                .reasons(entry.reasons())
                .source(entry.source())
                .averageRating(ratingSummary.average())
                .ratingCount(ratingSummary.count())
                .build();
    }

    private record RatingSummary(double average, long count) {
        static final RatingSummary EMPTY = new RatingSummary(0.0, 0L);
    }

    private record ReasonScore(String label, double weight) { }

    private record ScoredDocument(Document document, double score, List<String> reasons, String source) { }

    private record UserSignalProfile(
            String major,
            Set<String> majorTokens,
            Map<Long, Double> categoryWeights,
            Map<String, Double> authorWeights,
            Set<String> seedTokens,
            List<Long> seedDocumentIds,
            Set<Long> interactedDocumentIds,
            Set<Long> dislikedDocumentIds,
            Set<Long> excludedDocumentIds
    ) { }
}
