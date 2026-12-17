import unittest
from unittest.mock import patch

from schemas import ChatRequest
from services import chat_service

CATALOG = [
    {"title": "Giáo trình Java cơ bản", "author": "Nguyễn Văn A", "categoryName": "Lập trình",
     "description": "Cú pháp Java, hướng đối tượng."},
    {"title": "Cơ sở dữ liệu SQL", "author": "Trần Thị B", "categoryName": "Cơ sở dữ liệu",
     "description": "Truy vấn SELECT, JOIN, khóa chính."},
]


class LibraryChatTests(unittest.TestCase):
    def test_catalog_lists_question_relevant_documents_first(self):
        text = chat_service.build_catalog_text(CATALOG, "có tài liệu về sql không")
        self.assertTrue(text.startswith("- Cơ sở dữ liệu SQL"))
        self.assertIn("tác giả: Nguyễn Văn A", text)

    def test_catalog_is_truncated_to_budget(self):
        text = chat_service.build_catalog_text(CATALOG, "java", max_chars=130)
        self.assertIn("Giáo trình Java cơ bản", text)
        self.assertIn("còn 1 tài liệu khác", text)

    @patch("services.chat_service.vector_service.has_vector_store", return_value=False)
    @patch("services.chat_service.document_service.get_document_catalog", return_value=CATALOG)
    @patch("services.chat_service.call_llm", return_value="Thư viện có **Giáo trình Java cơ bản**.")
    def test_document_question_is_answered_from_database_catalog(self, call_llm, _catalog, _vector):
        result = chat_service.chat(ChatRequest(message="có tài liệu tham khảo k"))

        self.assertEqual("LIBRARY", result["answerMode"])
        self.assertEqual("Thư viện có **Giáo trình Java cơ bản**.", result["message"])
        prompt = call_llm.call_args.args[0]
        self.assertIn("Giáo trình Java cơ bản", prompt)
        self.assertIn("tổng cộng 2 tài liệu", prompt)

    @patch("services.chat_service.vector_service.has_vector_store", return_value=False)
    @patch("services.chat_service.document_service.get_document_catalog",
           side_effect=chat_service.document_service.BackendUnavailableError("down"))
    @patch("services.chat_service.call_llm_with_guard", return_value=("Trả lời chung", False))
    def test_falls_back_to_general_answer_without_catalog_or_passages(self, _guard, _catalog, _vector):
        result = chat_service.chat(ChatRequest(message="Quang hợp là gì?"))
        self.assertEqual("GENERAL", result["answerMode"])


if __name__ == "__main__":
    unittest.main()
