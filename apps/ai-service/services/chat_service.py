import logging
import re
from typing import Dict, List, Optional

from config import (
    MAX_CATALOG_CHARS,
    MAX_CONTEXT_LENGTH,
    MAX_HISTORY_MESSAGES,
    SIMILARITY_THRESHOLD,
    TOP_K,
)
from schemas import ChatRequest
from services import document_service, vector_service
from services.llm_service import build_general_prompt, call_llm, call_llm_with_guard
from services.retrieval_policy import select_relevant_documents

logger = logging.getLogger("ai_service")


DOCUMENT_COUNT_PATTERNS = (
    "hệ thống có bao nhiêu tài liệu",
    "có bao nhiêu tài liệu",
    "tổng số tài liệu",
    "số lượng tài liệu",
)


def robust_sanitize(text) -> str:
    if text is None:
        return ""
    if not isinstance(text, str):
        text = str(text)
    return re.sub(r"[\ud800-\udfff]", "", text)


def build_history_text(history: Optional[List[Dict[str, str]]]) -> str:
    if not history:
        return ""

    lines: List[str] = []

    for item in history[-MAX_HISTORY_MESSAGES:]:
        role = robust_sanitize(item.get("role", "")).upper()
        content = robust_sanitize(item.get("content", "")).strip()

        if not content:
            continue

        if role == "USER":
            lines.append(f"Người dùng: {content}")
        elif role == "AI":
            lines.append(f"AI: {content}")
        else:
            lines.append(f"{role or 'Tin nhắn'}: {content}")

    return "\n".join(lines)


def is_document_count_query(question: str) -> bool:
    return any(pattern in robust_sanitize(question).lower() for pattern in DOCUMENT_COUNT_PATTERNS)


def _document_count_response(question: str, conversation_id: Optional[str]) -> dict:
    try:
        count = document_service.get_document_count_from_backend()
        message = f"Hiện hệ thống có {count} tài liệu đã được duyệt."
    except document_service.BackendUnavailableError:
        message = "Chưa thể lấy số lượng tài liệu hiện tại vì hệ thống thư viện đang không phản hồi."
    return {
        "message": message,
        "documents": [],
        "answerMode": "DOCUMENT_COUNT",
        "sources": [],
        "conversationId": robust_sanitize(conversation_id),
    }


def _general_chat_response(question: str, history_text: str, conversation_id: Optional[str]) -> dict:
    prompt = build_general_prompt(question, history_text)
    clean_response, _ = call_llm_with_guard(prompt, question, history_text)

    return {
        "message": clean_response + (
            "\n\n> Câu trả lời sử dụng kiến thức chung của mô hình, "
            "không trích dẫn tài liệu nội bộ."
        ),
        "documents": [],
        "answerMode": "GENERAL",
        "sources": [],
        "conversationId": robust_sanitize(conversation_id),
    }


def _format_catalog_entry(item: dict) -> str:
    parts = [f"- {robust_sanitize(item.get('title')).strip() or 'Tài liệu không tên'}"]
    if item.get("author"):
        parts.append(f"tác giả: {robust_sanitize(item.get('author')).strip()}")
    if item.get("categoryName"):
        parts.append(f"danh mục: {robust_sanitize(item.get('categoryName')).strip()}")
    description = " ".join(robust_sanitize(item.get("description")).split())
    if description:
        parts.append(f"mô tả: {description[:300]}")
    return " | ".join(parts)


def build_catalog_text(catalog: List[dict], question: str, max_chars: int = MAX_CATALOG_CHARS) -> str:
    """Render the database catalog for the prompt, most question-relevant documents first."""
    question_words = set(document_service.normalize_words(question))

    def relevance(item: dict) -> int:
        text = " ".join(
            robust_sanitize(item.get(field))
            for field in ("title", "author", "categoryName", "description")
        )
        return len(question_words & set(document_service.normalize_words(text)))

    ranked = sorted(catalog, key=relevance, reverse=True)

    lines: List[str] = []
    used = 0
    for item in ranked:
        line = _format_catalog_entry(item)
        if used + len(line) + 1 > max_chars:
            lines.append(f"(… còn {len(ranked) - len(lines)} tài liệu khác không hiển thị do giới hạn độ dài)")
            break
        lines.append(line)
        used += len(line) + 1

    return "\n".join(lines)


def _build_library_prompt(
    question: str,
    history_text: str,
    catalog_text: str,
    catalog_size: int,
    passages: str,
) -> str:
    return f"""
Bạn là trợ lý AI học tập của thư viện số LIBRIA. Bạn trả lời câu hỏi của
người học dựa trên DỮ LIỆU THƯ VIỆN bên dưới, gồm:
(1) Danh mục tài liệu đang có trong cơ sở dữ liệu (tên, tác giả, danh mục, mô tả).
(2) Các đoạn nội dung trích từ file PDF của tài liệu, nếu có đoạn liên quan.

QUY TẮC BẮT BUỘC:
- Chỉ trả lời bằng tiếng Việt, tự nhiên, rõ ràng, đúng trọng tâm.
- Không chào hỏi, không tự giới thiệu; đi thẳng vào câu trả lời.
- Câu hỏi về tài liệu (có tài liệu nào, tài liệu về chủ đề X, của tác giả Y,
  thuộc danh mục Z, nên đọc gì, tài liệu A nói về gì...): chỉ dựa vào danh
  mục và đoạn trích. Nêu đúng tên tài liệu như trong danh mục (in đậm), kèm
  tác giả/danh mục khi hữu ích. Tuyệt đối không bịa ra tài liệu không có
  trong danh mục.
- Nếu thư viện không có tài liệu phù hợp, nói rõ là hiện chưa có, rồi gợi ý
  tài liệu gần nhất trong danh mục nếu có.
- Câu hỏi về kiến thức: ưu tiên dùng đoạn trích PDF; không bịa số liệu, tên
  riêng, chi tiết không có trong tài liệu. Không tự liệt kê số trang — hệ
  thống sẽ tự thêm phần nguồn.
- Nếu câu hỏi không liên quan đến tài liệu và dữ liệu thư viện không đủ, được
  trả lời bằng kiến thức chung nhưng phải ghi rõ ở cuối: "(Trả lời theo kiến
  thức chung, không lấy từ tài liệu trong thư viện.)" và gợi ý tài liệu liên
  quan trong danh mục nếu có.
- Câu hỏi nối tiếp ("nó", "tài liệu đó", "còn cái khác"): xác định đối tượng
  từ lịch sử hội thoại; nếu vẫn không rõ, hỏi lại người dùng.
- Dùng danh sách khi liệt kê nhiều tài liệu; trả lời súc tích, khoảng
  100-250 từ, không dừng giữa câu.

Lịch sử hội thoại:
{history_text if history_text else "Không có."}

Danh mục tài liệu trong thư viện (tổng cộng {catalog_size} tài liệu đã duyệt):
{catalog_text if catalog_text else "Chưa lấy được danh mục tài liệu."}

Đoạn trích nội dung PDF liên quan:
{passages[:MAX_CONTEXT_LENGTH] if passages else "Không có đoạn trích phù hợp."}

Câu hỏi hiện tại: {question}

Trả lời bằng tiếng Việt:
"""


def _build_context_from_docs(filtered_docs: List, resolved_titles: dict) -> str:
    context_parts: List[str] = []

    for doc in filtered_docs:
        source_name = document_service.get_display_title(doc, resolved_titles)
        page = doc.metadata.get("page", 0)
        content = robust_sanitize(doc.page_content)

        context_parts.append(
            f"[Giáo trình: {source_name} - Trang {page + 1}]: {content}"
        )

    return "\n\n".join(context_parts)


def _build_citation_text(filtered_docs: List, resolved_titles: dict) -> str:
    sources: Dict[str, dict] = {}

    for doc in filtered_docs:
        display_title = document_service.get_display_title(doc, resolved_titles)
        page = doc.metadata.get("page", 0) + 1

        if display_title not in sources:
            sources[display_title] = {
                "pages": set(),
                "url": doc.metadata.get("originalFileUrl", ""),
            }
        sources[display_title]["pages"].add(page)

    citation_parts: List[str] = []

    for src_name, source in sorted(sources.items(), key=lambda x: x[0]):
        sorted_pages = sorted(list(source["pages"]))[:3]
        pages_str = ", ".join(map(str, sorted_pages))
        # Storage paths are implementation details and can also disclose the
        # server's internal upload layout. The API already returns structured
        # document metadata for clients that need to open a source.
        citation_parts.append(f"- **{src_name}** — trang {pages_str}")

    if not citation_parts:
        return ""

    return "### Nguồn tài liệu trong hệ thống\n\n" + "\n".join(citation_parts)


def chat(request: ChatRequest) -> dict:
    try:
        question = robust_sanitize(request.message).strip()
        history_text = build_history_text(request.history)

        logger.info("HISTORY RECEIVED:")
        logger.info(history_text if history_text else "NO HISTORY")

        if not question:
            return {
                "message": "Bạn vui lòng nhập câu hỏi để mình hỗ trợ nhé.",
                "documents": [],
                "conversationId": robust_sanitize(request.conversationId),
            }

        # A count is authoritative metadata from Spring Boot; it does not
        # depend on FAISS being available.
        if is_document_count_query(question):
            return _document_count_response(question, request.conversationId)

        try:
            catalog = document_service.get_document_catalog()
        except document_service.BackendUnavailableError:
            logger.warning("Could not load document catalog from backend", exc_info=True)
            catalog = []

        filtered_docs: List = []
        if vector_service.has_vector_store():
            search_query = question
            if history_text and len(question.split()) <= 8:
                search_query = history_text[-500:] + "\nCâu hỏi hiện tại: " + question

            docs_with_scores = vector_service.similarity_search_with_score(search_query, k=TOP_K)
            sorted_docs_with_scores = sorted(docs_with_scores, key=lambda x: x[1])
            filtered_docs = select_relevant_documents(
                sorted_docs_with_scores,
                question,
                SIMILARITY_THRESHOLD,
                max_documents=4,
            )

            logger.info(f"RAG docs selected: {len(filtered_docs)}")
            for doc, score in sorted_docs_with_scores[:5]:
                logger.info(
                    f"RAG score={score:.3f}, title={doc.metadata.get('title')}, "
                    f"source={doc.metadata.get('source')}, page={doc.metadata.get('page')}"
                )

        if not catalog and not filtered_docs:
            return _general_chat_response(question, history_text, request.conversationId)

        resolved_titles = document_service.resolve_titles_for_docs(filtered_docs) if filtered_docs else {}
        passages = _build_context_from_docs(filtered_docs, resolved_titles)

        prompt = _build_library_prompt(
            question,
            history_text,
            build_catalog_text(catalog, question),
            len(catalog),
            passages,
        )
        final_message = call_llm(prompt)

        citation_text = _build_citation_text(filtered_docs, resolved_titles)
        if citation_text:
            final_message += "\n\n" + citation_text

        rag_documents = document_service.build_documents_payload_from_docs(
            filtered_docs,
            resolved_titles
        )

        return {
            "message": final_message,
            "documents": rag_documents,
            "answerMode": "LIBRARY",
            "sources": rag_documents,
            "conversationId": robust_sanitize(request.conversationId),
        }

    except Exception as e:
        logger.error("AI service chat exception", exc_info=True)
        return {
            "message": f"Lỗi hệ thống AI service: {robust_sanitize(str(e))}",
            "documents": [],
            "conversationId": "error",
        }
