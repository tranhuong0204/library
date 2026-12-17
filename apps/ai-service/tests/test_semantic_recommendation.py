import unittest
from types import SimpleNamespace
from unittest.mock import patch

from schemas import SemanticRecommendRequest
from services import recommendation_service


class SemanticRecommendationTests(unittest.TestCase):
    @patch("services.recommendation_service.vector_service.has_vector_store", return_value=False)
    def test_returns_empty_when_vector_store_not_loaded(self, _has_store):
        result = recommendation_service.recommend_semantic(
            SemanticRecommendRequest(queryText="Machine learning", limit=5)
        )
        self.assertEqual({"recommendations": []}, result)

    @patch("services.recommendation_service.vector_service.has_vector_store", return_value=True)
    @patch("services.recommendation_service.vector_service.get_all_vector_docs")
    @patch("services.recommendation_service.vector_service.similarity_search_with_score")
    def test_groups_by_document_id_and_excludes_seed_and_excluded_ids(
        self, mock_search, mock_all_docs, _has_store
    ):
        mock_all_docs.return_value = [
            SimpleNamespace(
                page_content="Mạng nơ-ron tích chập và học sâu",
                metadata={"document_id": "10", "title": "Deep Learning"},
            )
        ]
        mock_search.return_value = [
            (SimpleNamespace(page_content="...", metadata={"document_id": "10"}), 0.05),
            (SimpleNamespace(page_content="...", metadata={"document_id": "12"}), 0.8),
            (SimpleNamespace(page_content="...", metadata={"document_id": "11"}), 0.2),
            (SimpleNamespace(page_content="...", metadata={"document_id": "11"}), 0.5),
            (SimpleNamespace(page_content="...", metadata={"document_id": "99"}), 0.1),
        ]

        result = recommendation_service.recommend_semantic(
            SemanticRecommendRequest(
                seedDocumentIds=["10"],
                excludeDocumentIds=["99"],
                limit=5,
            )
        )

        recs = result["recommendations"]
        self.assertEqual(["11", "12"], [item["documentId"] for item in recs])
        self.assertGreater(recs[0]["score"], recs[1]["score"])


if __name__ == "__main__":
    unittest.main()
