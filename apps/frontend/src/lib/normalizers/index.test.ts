import { describe, expect, it } from 'vitest';
import {
  buildDocumentReadUrl,
  normalizeDocument,
  normalizeDocumentComment,
  normalizeDocumentRating,
  normalizeGroupChat,
  normalizeReadingHistory,
  normalizeRecommendedDocument,
  normalizeUser,
  resolveAssetUrl,
} from './index';

describe('API response normalizers', () => {
  it('normalizes legacy user field names without losing false values', () => {
    expect(normalizeUser({
      UserID: 7,
      Username: 'student',
      Email: 'student@example.com',
      FullName: 'Student',
      Role: 'USER',
      Active: false,
    })).toMatchObject({
      id: 7,
      username: 'student',
      active: false,
    });
  });

  it('builds backend URLs for relative assets and preserves absolute URLs', () => {
    expect(resolveAssetUrl('/uploads/book.pdf')).toBe('http://localhost:8080/uploads/book.pdf');
    expect(resolveAssetUrl('https://cdn.example.com/book.pdf')).toBe(
      'https://cdn.example.com/book.pdf',
    );
  });

  it('normalizes document counters when the API returns zero', () => {
    expect(normalizeDocument({
      DocumentID: 9,
      Title: 'Test',
      ViewCount: 0,
    })).toMatchObject({
      id: 9,
      viewCount: 0,
    });
  });

  it('normalizes reading history entries and builds resume page URLs', () => {
    expect(normalizeReadingHistory({
      id: 3,
      exists: true,
      documentId: 12,
      title: 'Spring Boot Guide',
      coverUrl: '/uploads/thumbnails/cover.png',
      fileUrl: '/uploads/documents/book.pdf',
      lastPage: 7,
      totalPages: 28,
      progressPercent: 25,
      lastReadAt: '2026-12-07T00:00:00',
    })).toMatchObject({
      id: 3,
      exists: true,
      documentId: 12,
      coverUrl: 'http://localhost:8080/uploads/thumbnails/cover.png',
      fileUrl: 'http://localhost:8080/uploads/documents/book.pdf',
      lastPage: 7,
      totalPages: 28,
      progressPercent: 25,
    });

    expect(buildDocumentReadUrl('http://localhost:8080/uploads/book.pdf', 1)).toBe(
      'http://localhost:8080/uploads/book.pdf',
    );
    expect(buildDocumentReadUrl('http://localhost:8080/uploads/book.pdf', 14)).toBe(
      'http://localhost:8080/uploads/book.pdf#page=14',
    );
    expect(buildDocumentReadUrl('http://localhost:8080/uploads/book.pdf#page=2', 9)).toBe(
      'http://localhost:8080/uploads/book.pdf#page=9',
    );
    expect(buildDocumentReadUrl('', 5)).toBe('');
  });

  it('unwraps a newly created document comment', () => {
    expect(normalizeDocumentComment({
      message: 'Đã gửi bình luận',
      comment: {
        id: 12,
        content: 'Nội dung hữu ích',
        userId: 7,
        fullName: 'Nguyễn Văn A',
        createdAt: '2026-08-05T09:00:00',
      },
    })).toMatchObject({
      id: 12,
      content: 'Nội dung hữu ích',
      userId: 7,
      authorName: 'Nguyễn Văn A',
    });
  });

  it('preserves the current user rating returned as myRating', () => {
    expect(normalizeDocumentRating({
      averageRating: 4.5,
      ratingCount: 2,
      myRating: 5,
    })).toEqual({
      averageRating: 4.5,
      ratingCount: 2,
      userRating: 5,
    });
  });

  it('returns a null attachment URL when a chat message has no attachment', () => {
    expect(normalizeGroupChat({ ChatID: 11, Content: 'hello' }).attachmentUrl).toBeNull();
  });

  it('normalizes recommended documents with reasons and rating stats', () => {
    expect(normalizeRecommendedDocument({
      id: 14,
      title: 'Deep Learning cơ bản',
      categoryName: 'Trí tuệ nhân tạo',
      viewCount: 25,
      score: 8.5,
      reason: 'Phù hợp chuyên ngành Trí tuệ nhân tạo',
      reasons: ['Phù hợp chuyên ngành Trí tuệ nhân tạo', 'Cùng danh mục Trí tuệ nhân tạo'],
      source: 'HYBRID',
      averageRating: 4.8,
      ratingCount: 6,
    })).toMatchObject({
      id: 14,
      title: 'Deep Learning cơ bản',
      score: 8.5,
      reason: 'Phù hợp chuyên ngành Trí tuệ nhân tạo',
      reasons: ['Phù hợp chuyên ngành Trí tuệ nhân tạo', 'Cùng danh mục Trí tuệ nhân tạo'],
      source: 'HYBRID',
      averageRating: 4.8,
      ratingCount: 6,
    });
  });
});
