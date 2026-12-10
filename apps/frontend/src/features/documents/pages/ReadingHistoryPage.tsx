import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import { apiClient } from '@/lib/api/client';
import { buildDocumentReadUrl, normalizeReadingHistory } from '@/lib/normalizers';
import { formatDate } from '@/lib/formatters';
import { AppShell } from '@/components/layout/AppShell';
import { PageHeader } from '@/components/ui/PageHeader';
import { Card, CardBody } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Progress } from '@/components/ui/Progress';
import { EmptyState } from '@/components/feedback/EmptyState';
import { BookOpen, Clock, ExternalLink, History, Trash2 } from 'lucide-react';
import { toast } from 'sonner';
import type { ReadingHistoryItem } from '@/types';

export default function ReadingHistoryPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const { data: historyList = [], isLoading } = useQuery<ReadingHistoryItem[]>({
    queryKey: ['reading-history', 'list'],
    queryFn: async () => {
      const res = await apiClient.get('/reading-history');
      return (Array.isArray(res.data) ? res.data : []).map(normalizeReadingHistory);
    },
  });

  const removeHistoryMutation = useMutation({
    mutationFn: async (documentId: number) => {
      await apiClient.delete(`/reading-history/${documentId}`);
      return documentId;
    },
    onSuccess: (documentId) => {
      queryClient.setQueryData(
        ['reading-history', 'list'],
        (current: ReadingHistoryItem[] | undefined) =>
          (current || []).filter((item) => item.documentId !== documentId),
      );
      queryClient.invalidateQueries({ queryKey: ['reading-history', 'detail', documentId] });
      toast.success('Đã xóa tài liệu khỏi lịch sử đọc.');
    },
    onError: (error: any) => {
      toast.error(error.message || 'Không thể xóa tài liệu khỏi lịch sử đọc.');
    },
  });

  const touchProgressMutation = useMutation({
    mutationFn: async (item: ReadingHistoryItem) => {
      const body: Record<string, number> = { lastPage: Math.max(1, item.lastPage) };
      if (item.totalPages && item.totalPages >= 1) {
        body.totalPages = item.totalPages;
      }
      const res = await apiClient.put(`/reading-history/${item.documentId}`, body);
      return normalizeReadingHistory(res.data);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['reading-history', 'detail', updated.documentId], updated);
      queryClient.invalidateQueries({ queryKey: ['reading-history', 'list'] });
    },
  });

  return (
    <AppShell>
      <PageHeader
        title="Lịch sử đọc"
        description="Theo dõi các tài liệu đã mở và quay lại đúng trang bạn đang đọc dở."
      />

      {isLoading ? (
        <div className="grid-responsive-cards" style={{ marginTop: 'var(--spacing-4)' }}>
          {Array.from({ length: 4 }).map((_, i) => (
            <Card key={i}>
              <div className="skeleton-shimmer" style={{ height: '160px' }} />
              <CardBody style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                <div className="skeleton-shimmer" style={{ height: '20px', width: '70%' }} />
                <div className="skeleton-shimmer" style={{ height: '14px', width: '50%' }} />
              </CardBody>
            </Card>
          ))}
        </div>
      ) : historyList.length === 0 ? (
        <div style={{ marginTop: 'var(--spacing-8)' }}>
          <EmptyState
            title="Chưa có lịch sử đọc"
            message="Khi bạn mở đọc tài liệu trong thư viện, danh sách tài liệu đã đọc và trang cuối cùng sẽ được lưu tự động tại đây."
            icon={<History size={48} style={{ color: 'var(--color-primary-400)' }} />}
            actionText="Khám phá thư viện"
            onAction={() => navigate('/library')}
          />
        </div>
      ) : (
        <div className="grid-responsive-cards" style={{ marginTop: 'var(--spacing-4)' }}>
          {historyList.map((item) => {
            const resumeUrl = buildDocumentReadUrl(item.fileUrl, item.lastPage);
            const pageLabel = item.totalPages
              ? `Trang ${item.lastPage} / ${item.totalPages}`
              : `Trang ${item.lastPage}`;

            return (
              <Card
                key={item.documentId}
                hoverable
                className="library-document-card"
                onClick={() => navigate(`/library/${item.documentId}?resume=1`)}
                style={{ cursor: 'pointer', display: 'flex', flexDirection: 'column', height: '100%' }}
              >
                <div
                  className="library-card-cover"
                  style={{
                    position: 'relative',
                    overflow: 'hidden',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'center',
                  }}
                >
                  {item.coverUrl ? (
                    <img
                      src={item.coverUrl}
                      alt={item.title}
                      style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                    />
                  ) : (
                    <BookOpen size={48} style={{ color: 'var(--color-slate-300)' }} />
                  )}
                  <Badge
                    variant="primary"
                    style={{ position: 'absolute', bottom: '8px', left: '8px', fontSize: '11px' }}
                  >
                    {pageLabel}
                  </Badge>
                  <button
                    type="button"
                    aria-label={`Xóa ${item.title} khỏi lịch sử đọc`}
                    title="Xóa khỏi lịch sử đọc"
                    disabled={removeHistoryMutation.isPending && removeHistoryMutation.variables === item.documentId}
                    onClick={(event) => {
                      event.stopPropagation();
                      removeHistoryMutation.mutate(item.documentId);
                    }}
                    style={{
                      position: 'absolute',
                      top: '8px',
                      right: '8px',
                      zIndex: 2,
                      background: 'rgba(255, 255, 255, 0.92)',
                      border: '1px solid var(--color-slate-200)',
                      borderRadius: 'var(--radius-full)',
                      padding: '6px',
                      display: 'inline-flex',
                      alignItems: 'center',
                      justifyContent: 'center',
                      cursor: 'pointer',
                      boxShadow: 'var(--shadow-sm)',
                    }}
                  >
                    <Trash2 size={15} style={{ color: 'var(--color-danger-600)' }} />
                  </button>
                </div>

                <CardBody style={{ flex: 1, display: 'flex', flexDirection: 'column', gap: 'var(--spacing-2)' }}>
                  <h3
                    style={{
                      fontSize: 'var(--text-sm)',
                      fontWeight: 700,
                      color: 'var(--color-slate-900)',
                      lineHeight: '1.4',
                      margin: 0,
                      display: '-webkit-box',
                      WebkitLineClamp: 2,
                      WebkitBoxOrient: 'vertical',
                      overflow: 'hidden',
                    }}
                    title={item.title}
                  >
                    {item.title}
                  </h3>
                  <p style={{ fontSize: 'var(--text-xs)', color: 'var(--color-slate-500)', margin: 0 }}>
                    {item.author || 'Chưa cập nhật tác giả'}
                  </p>
                  {item.categoryName && (
                    <p style={{ fontSize: 'var(--text-xs)', color: 'var(--color-primary-600)', fontWeight: 600, margin: 0 }}>
                      {item.categoryName}
                    </p>
                  )}

                  {item.totalPages ? (
                    <div style={{ display: 'flex', flexDirection: 'column', gap: '4px', marginTop: '4px' }}>
                      <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: '11px', color: 'var(--color-slate-500)' }}>
                        <span>Tiến độ</span>
                        <strong>{item.progressPercent}%</strong>
                      </div>
                      <Progress value={item.progressPercent} />
                    </div>
                  ) : null}

                  <div
                    style={{
                      marginTop: 'auto',
                      paddingTop: 'var(--spacing-2)',
                      borderTop: '1px solid var(--color-slate-100)',
                      display: 'flex',
                      alignItems: 'center',
                      justifyContent: 'space-between',
                      gap: 'var(--spacing-2)',
                      fontSize: 'var(--text-xs)',
                      color: 'var(--color-slate-500)',
                    }}
                  >
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px' }}>
                      <Clock size={12} />
                      {item.lastReadAt ? formatDate(item.lastReadAt) : 'Vừa đọc'}
                    </span>
                    {resumeUrl && (
                      <a
                        href={resumeUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        onClick={(event) => {
                          event.stopPropagation();
                          touchProgressMutation.mutate(item);
                        }}
                        style={{
                          display: 'inline-flex',
                          alignItems: 'center',
                          gap: '4px',
                          fontWeight: 600,
                          color: 'var(--color-primary-700)',
                          textDecoration: 'none',
                        }}
                      >
                        <span>Đọc tiếp Tr.{item.lastPage}</span>
                        <ExternalLink size={12} />
                      </a>
                    )}
                  </div>
                </CardBody>
              </Card>
            );
          })}
        </div>
      )}
    </AppShell>
  );
}
