import logging
from typing import Dict, List

from schemas import SemanticRecommendRequest
from services import vector_service
from services.document_service import robust_sanitize

logger = logging.getLogger("ai_service")


def _build_seed_query(request: SemanticRecommendRequest) -> str:
    parts: List[str] = []
    query_text = robust_sanitize(request.queryText).strip()
    if query_text:
        parts.append(query_text)

    seed_ids = {str(doc_id).strip() for doc_id in (request.seedDocumentIds or []) if str(doc_id).strip()}
    if seed_ids:
        chunks_per_seed: Dict[str, int] = {}
        for doc in vector_service.get_all_vector_docs():
            doc_id = str(doc.metadata.get("document_id") or "").strip()
            if doc_id not in seed_ids:
                continue
            count = chunks_per_seed.get(doc_id, 0)
            if count >= 2:
                continue
            title = robust_sanitize(doc.metadata.get("title") or "").strip()
            content = " ".join(robust_sanitize(doc.page_content).split())[:500]
            if count == 0 and title:
                parts.append(title)
            if content:
                parts.append(content)
            chunks_per_seed[doc_id] = count + 1
            if len(parts) >= 12:
                break

    combined = "\n".join(parts).strip()
    return combined[:2400]


def recommend_semantic(request: SemanticRecommendRequest) -> dict:
    if not vector_service.has_vector_store():
        return {"recommendations": []}

    limit = max(1, min(int(request.limit or 8), 24))
    query = _build_seed_query(request)
    if not query:
        return {"recommendations": []}

    excluded = {
        str(doc_id).strip()
        for doc_id in [*(request.seedDocumentIds or []), *(request.excludeDocumentIds or [])]
        if str(doc_id).strip()
    }

    search_k = max(20, limit * 5)
    docs_with_scores = vector_service.similarity_search_with_score(query, k=search_k)

    best_by_doc: Dict[str, float] = {}
    for doc, distance in docs_with_scores:
        doc_id = str(doc.metadata.get("document_id") or "").strip()
        if not doc_id or doc_id in excluded:
            continue

        similarity = 1.0 / (1.0 + max(0.0, float(distance)))
        previous = best_by_doc.get(doc_id)
        if previous is None or similarity > previous:
            best_by_doc[doc_id] = similarity

    ranked = sorted(best_by_doc.items(), key=lambda item: item[1], reverse=True)[:limit]
    return {
        "recommendations": [
            {"documentId": doc_id, "score": round(score, 4)}
            for doc_id, score in ranked
        ]
    }
