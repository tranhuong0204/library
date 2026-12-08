import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '@/lib/api/client';
import { normalizeReadingHistory } from '@/lib/normalizers';
import type { ReadingHistoryItem } from '@/types';

export interface SaveReadingProgressPayload {
  lastPage: number;
  totalPages?: number | null;
}

export function useReadingProgress(documentId: number, enabled: boolean) {
  const queryClient = useQueryClient();

  const query = useQuery<ReadingHistoryItem>({
    queryKey: ['reading-history', 'detail', documentId],
    queryFn: async () => {
      const res = await apiClient.get(`/reading-history/${documentId}`);
      return normalizeReadingHistory(res.data);
    },
    enabled,
  });

  const saveMutation = useMutation({
    mutationFn: async (payload: SaveReadingProgressPayload) => {
      const body: Record<string, number> = {
        lastPage: Math.max(1, Math.floor(payload.lastPage)),
      };
      if (payload.totalPages && payload.totalPages >= 1) {
        body.totalPages = Math.floor(payload.totalPages);
      }
      const res = await apiClient.put(`/reading-history/${documentId}`, body);
      return normalizeReadingHistory(res.data);
    },
    onSuccess: (updated) => {
      queryClient.setQueryData(['reading-history', 'detail', documentId], updated);
      queryClient.invalidateQueries({ queryKey: ['reading-history', 'list'] });
    },
  });

  const removeMutation = useMutation({
    mutationFn: async () => {
      await apiClient.delete(`/reading-history/${documentId}`);
    },
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['reading-history', 'detail', documentId] });
      queryClient.invalidateQueries({ queryKey: ['reading-history', 'list'] });
    },
  });

  return {
    readingProgress: query.data,
    isProgressLoading: query.isLoading,
    saveProgress: saveMutation.mutate,
    saveProgressAsync: saveMutation.mutateAsync,
    isSavingProgress: saveMutation.isPending,
    removeProgress: removeMutation.mutate,
    isRemovingProgress: removeMutation.isPending,
  };
}
