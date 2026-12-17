from typing import Optional, List, Dict
from pydantic import BaseModel, Field


class ChatRequest(BaseModel):
    message: str
    conversationId: Optional[str] = None
    history: Optional[List[Dict[str, str]]] = []


class IngestRequest(BaseModel):
    filePath: Optional[str] = None
    fileUrl: Optional[str] = None
    title: Optional[str] = None
    documentId: Optional[str] = None


class SemanticRecommendRequest(BaseModel):
    seedDocumentIds: List[str] = Field(default_factory=list)
    queryText: Optional[str] = None
    excludeDocumentIds: List[str] = Field(default_factory=list)
    limit: int = 8