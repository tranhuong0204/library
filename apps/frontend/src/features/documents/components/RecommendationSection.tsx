import React from 'react';
import { useNavigate } from 'react-router-dom';
import { ArrowRight, BookOpen, Eye, Sparkles, Star } from 'lucide-react';
import type { RecommendedDocument } from '@/types';
import { Card, CardBody } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Button } from '@/components/ui/Button';

interface RecommendationSectionProps {
  title: string;
  subtitle?: string;
  kicker?: string;
  items: RecommendedDocument[];
  isLoading?: boolean;
  actionLabel?: string;
  onAction?: () => void;
  headerAddon?: React.ReactNode;
  skeletonCount?: number;
}

export const RecommendationSection: React.FC<RecommendationSectionProps> = ({
  title,
  subtitle,
  kicker = 'Gợi ý thông minh',
  items,
  isLoading = false,
  actionLabel,
  onAction,
  headerAddon,
  skeletonCount = 4,
}) => {
  const navigate = useNavigate();

  if (!isLoading && items.length === 0) {
    return null;
  }

  return (
    <section className="home-panel" aria-label={title}>
      <div className="home-panel-heading">
        <div>
          <span className="panel-icon is-violet">
            <Sparkles size={18} />
          </span>
          <div>
            <small>{kicker}</small>
            <h2>{title}</h2>
            {subtitle && (
              <p style={{ fontSize: 'var(--text-xs)', color: 'var(--color-slate-500)', margin: '2px 0 0' }}>
                {subtitle}
              </p>
            )}
          </div>
        </div>
        <div style={{ display: 'flex', alignItems: 'center', gap: 'var(--spacing-3)', flexWrap: 'wrap' }}>
          {headerAddon}
          {actionLabel && onAction && (
            <Button variant="text" size="sm" onClick={onAction}>
              {actionLabel} <ArrowRight size={14} />
            </Button>
          )}
        </div>
      </div>

      {isLoading ? (
        <div className="grid-responsive-cards" style={{ marginTop: 'var(--spacing-4)' }}>
          {Array.from({ length: skeletonCount }).map((_, index) => (
            <Card key={index}>
              <div className="skeleton-shimmer" style={{ height: '140px' }} />
              <CardBody style={{ display: 'flex', flexDirection: 'column', gap: '8px' }}>
                <div className="skeleton-shimmer" style={{ height: '18px', width: '75%' }} />
                <div className="skeleton-shimmer" style={{ height: '14px', width: '50%' }} />
                <div className="skeleton-shimmer" style={{ height: '14px', width: '40%' }} />
              </CardBody>
            </Card>
          ))}
        </div>
      ) : (
        <div className="grid-responsive-cards" style={{ marginTop: 'var(--spacing-4)' }}>
          {items.map((doc) => (
            <Card
              key={doc.id}
              hoverable
              className="library-document-card"
              onClick={() => navigate(`/library/${doc.id}`)}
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
                {doc.coverUrl ? (
                  <img
                    src={doc.coverUrl}
                    alt={doc.title}
                    style={{ width: '100%', height: '100%', objectFit: 'cover' }}
                    loading="lazy"
                  />
                ) : (
                  <BookOpen size={44} style={{ color: 'var(--color-slate-300)' }} />
                )}
                {doc.source === 'HYBRID_AI' && (
                  <Badge
                    variant="accent"
                    style={{
                      position: 'absolute',
                      top: '8px',
                      left: '8px',
                      fontSize: '10px',
                      display: 'inline-flex',
                      alignItems: 'center',
                      gap: '4px',
                    }}
                  >
                    <Sparkles size={10} />
                    <span>AI Semantic</span>
                  </Badge>
                )}
                <Badge
                  variant="primary"
                  style={{ position: 'absolute', bottom: '8px', right: '8px', fontSize: '10px' }}
                >
                  {doc.fileType || 'PDF'}
                </Badge>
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
                  title={doc.title}
                >
                  {doc.title}
                </h3>

                <p style={{ fontSize: 'var(--text-xs)', color: 'var(--color-slate-500)', margin: 0 }}>
                  {doc.author || 'Chưa cập nhật tác giả'} · {doc.categoryName || 'Tài liệu'}
                </p>

                {doc.reason && (
                  <div style={{ display: 'flex', alignItems: 'flex-start', gap: '4px', marginTop: '2px' }}>
                    <Badge
                      variant="info"
                      style={{
                        fontSize: '11px',
                        fontWeight: 600,
                        lineHeight: 1.35,
                        whiteSpace: 'normal',
                        textAlign: 'left',
                      }}
                    >
                      {doc.reason}
                    </Badge>
                  </div>
                )}

                <div
                  style={{
                    marginTop: 'auto',
                    paddingTop: 'var(--spacing-2)',
                    borderTop: '1px solid var(--color-slate-100)',
                    display: 'flex',
                    alignItems: 'center',
                    justifyContent: 'space-between',
                    fontSize: 'var(--text-xs)',
                    color: 'var(--color-slate-400)',
                  }}
                >
                  <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px' }}>
                    <Eye size={12} />
                    {doc.viewCount}
                  </span>
                  {doc.ratingCount && doc.ratingCount > 0 ? (
                    <span style={{ display: 'inline-flex', alignItems: 'center', gap: '4px', color: 'var(--color-warning-600)' }}>
                      <Star size={12} fill="currentColor" />
                      {(doc.averageRating || 0).toFixed(1)} ({doc.ratingCount})
                    </span>
                  ) : null}
                </div>
              </CardBody>
            </Card>
          ))}
        </div>
      )}
    </section>
  );
};
