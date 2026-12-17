
import { useEffect, useRef, useState } from 'react';
import { Document, Page, pdfjs } from 'react-pdf';

import 'react-pdf/dist/Page/AnnotationLayer.css';
import 'react-pdf/dist/Page/TextLayer.css';

pdfjs.GlobalWorkerOptions.workerSrc = new URL(
  'pdfjs-dist/build/pdf.worker.min.mjs',
  import.meta.url,
).toString();

interface PdfReaderProps {
  /** Blob URL của PDF đã được máy chủ gắn watermark người đọc và khóa quyền in/copy. */
  fileUrl: string;
  initialPage?: number;
  onPageChange?: (page: number, totalPages: number) => void;
}

export function PdfReader({
  fileUrl,
  initialPage = 1,
  onPageChange,
}: PdfReaderProps) {
  const [totalPages, setTotalPages] = useState(0);
  const [currentPage, setCurrentPage] = useState(initialPage);
  const [pageInput, setPageInput] = useState(String(initialPage));
  const [containerWidth, setContainerWidth] = useState(800);
  const [zoom, setZoom] = useState(1);
  const [error, setError] = useState('');
  const [isFullscreen, setIsFullscreen] = useState(false);

  const readerRef = useRef<HTMLDivElement>(null);
  const scrollRef = useRef<HTMLDivElement>(null);

  // Đặt lại trạng thái khi mở tài liệu khác
//   useEffect(() => {
//     setTotalPages(0);
//     setCurrentPage(1);
//     setPageInput('1');
//     setZoom(1);
//     setError('');
//   }, [fileUrl]);

  // Chặn copy, in và lưu trang trong lúc trình đọc đang mở.
  useEffect(() => {
    const handleKeyDown = (event: KeyboardEvent) => {
      const key = event.key.toLowerCase();
      if ((event.ctrlKey || event.metaKey) && ['c', 'p', 's'].includes(key)) {
        event.preventDefault();
        event.stopPropagation();
      }
    };

    const printStyle = document.createElement('style');
    printStyle.setAttribute('data-pdf-protection', '');
    printStyle.textContent = `
      @media print {
        body * { display: none !important; }
        body::after {
          content: 'Tài liệu được bảo vệ bản quyền - không cho phép in.';
          display: block;
          padding: 48px;
          font-size: 18px;
        }
      }
    `;

    window.addEventListener('keydown', handleKeyDown, true);
    document.head.appendChild(printStyle);

    return () => {
      window.removeEventListener('keydown', handleKeyDown, true);
      printStyle.remove();
    };
  }, []);

  // Tự động đo chiều rộng vùng đọc
  useEffect(() => {
    const element = scrollRef.current;
    if (!element) return;

    const observer = new ResizeObserver(() => {
      setContainerWidth(element.clientWidth);
    });

    observer.observe(element);
    setContainerWidth(element.clientWidth);

    return () => observer.disconnect();
  }, []);

  // Theo dõi trạng thái toàn màn hình
  useEffect(() => {
    const handleFullscreenChange = () => {
      setIsFullscreen(!!document.fullscreenElement);
    };

    document.addEventListener('fullscreenchange', handleFullscreenChange);

    return () => {
      document.removeEventListener(
        'fullscreenchange',
        handleFullscreenChange
      );
    };
  }, []);

  // Khi PDF tải xong
  const handleLoadSuccess = (pdf: { numPages: number }) => {
    console.log('PDF LOAD SUCCESS:', pdf.numPages);

    setTotalPages(pdf.numPages);

    const safePage = Math.min(
      Math.max(1, initialPage),
      pdf.numPages
    );

    setCurrentPage(safePage);
    setPageInput(String(safePage));

    onPageChange?.(safePage, pdf.numPages);
  };

//   useEffect(() => {
//     console.log('TOTAL PAGES STATE:', totalPages);
//   }, [totalPages]);

  // Cuộn đến một trang cụ thể
  const goToPage = (page: number) => {
    if (totalPages <= 0) return;

    const safePage = Math.min(
      Math.max(1, page),
      totalPages
    );

    const container = scrollRef.current;

    const target = container?.querySelector<HTMLElement>(
      `[data-page-number="${safePage}"]`
    );

    if (!container || !target) {
      console.warn('Không tìm thấy trang PDF:', safePage);
      return;
    }

    const containerRect = container.getBoundingClientRect();
    const targetRect = target.getBoundingClientRect();

    const scrollTop =
      container.scrollTop +
      targetRect.top -
      containerRect.top;

    container.scrollTo({
      top: scrollTop,
      behavior: 'smooth',
    });

    setCurrentPage(safePage);
    setPageInput(String(safePage));

    onPageChange?.(safePage, totalPages);
  };

  // Theo dõi trang đang nằm trong vùng đọc
  useEffect(() => {
    const container = scrollRef.current;

    if (!container || !totalPages) return;

    const pageElements = container.querySelectorAll(
      '[data-page-number]'
    );

    const observer = new IntersectionObserver(
      (entries) => {
        const visiblePages = entries
          .filter((entry) => entry.isIntersecting)
          .sort(
            (a, b) =>
              b.intersectionRatio - a.intersectionRatio
          );

        if (visiblePages.length > 0) {
          const page = Number(
            (visiblePages[0].target as HTMLElement).dataset
              .pageNumber
          );

          if (page > 0) {
            setCurrentPage(page);
            setPageInput(String(page));
            onPageChange?.(page, totalPages);
          }
        }
      },
      {
        root: container,
        threshold: [0.25, 0.5, 0.75],
      }
    );

    pageElements.forEach((element) => observer.observe(element));

    return () => observer.disconnect();
  }, [totalPages, onPageChange]);

  // Tự cuộn đến trang đã lưu khi mở PDF
  useEffect(() => {
    if (!totalPages) return;

    const safePage = Math.min(
      Math.max(1, initialPage),
      totalPages
    );

    const frame = requestAnimationFrame(() => {
      const target = scrollRef.current?.querySelector(
        `[data-page-number="${safePage}"]`
      );

      target?.scrollIntoView({
        behavior: 'auto',
        block: 'start',
      });
    });

    return () => cancelAnimationFrame(frame);
  }, [totalPages, initialPage]);

  const handleGoToPage = () => {
    const page = Number.parseInt(pageInput, 10);

    if (!Number.isFinite(page)) {
      setPageInput(String(currentPage));
      return;
    }

    goToPage(page);
  };

  const changeZoom = (amount: number) => {
    setZoom((current) =>
      Math.min(2, Math.max(0.5, current + amount))
    );
  };

  const toggleFullscreen = async () => {
    try {
      if (!document.fullscreenElement) {
        await readerRef.current?.requestFullscreen();
      } else {
        await document.exitFullscreen();
      }
    } catch (err) {
      console.error('Không thể bật toàn màn hình:', err);
    }
  };

  const pageWidth = Math.max(
    280,
    Math.min(containerWidth - 40, 1000)
  ) * zoom;

  return (
    <div
      ref={readerRef}
      onContextMenu={(event) => event.preventDefault()}
      onCopy={(event) => event.preventDefault()}
      onCut={(event) => event.preventDefault()}
      onDragStart={(event) => event.preventDefault()}
      style={{
        width: '100%',
        userSelect: 'none',
        WebkitUserSelect: 'none',
        background: '#f1f3f5',
        borderRadius: 12,
        overflow: 'hidden',
        border: '1px solid #e2e8f0',
      }}
    >
      {/* Thanh công cụ */}
      <div
        style={{
          position: 'sticky',
          top: 0,
          zIndex: 10,
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
          gap: 12,
          flexWrap: 'wrap',
          padding: '12px 16px',
          background: '#ffffff',
          borderBottom: '1px solid #e2e8f0',
        }}
      >
        <button
          type="button"
          onClick={() => goToPage(currentPage - 1)}
          disabled={currentPage <= 1 || !totalPages}
          style={toolButtonStyle}
        >
          ‹
        </button>

        <div
          style={{
            display: 'flex',
            alignItems: 'center',
            gap: 6,
            fontSize: 14,
          }}
        >
          <input
            type="number"
            min={1}
            max={totalPages || undefined}
            value={pageInput}
            disabled={!totalPages}
            onChange={(e) => setPageInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter') handleGoToPage();
            }}
            onBlur={handleGoToPage}
            style={{
              width: 55,
              padding: '7px',
              textAlign: 'center',
              border: '1px solid #cbd5e1',
              borderRadius: 6,
            }}
          />
        </div>

        <button
          type="button"
          onClick={() => goToPage(currentPage + 1)}
          disabled={!totalPages || currentPage >= totalPages}
          style={toolButtonStyle}
        >
          ›
        </button>

        <div
          style={{
            width: 1,
            height: 26,
            background: '#e2e8f0',
            margin: '0 4px',
          }}
        />

        <button
          type="button"
          onClick={() => changeZoom(-0.1)}
          disabled={zoom <= 0.5}
          style={toolButtonStyle}
        >
          −
        </button>

        <span
          style={{
            minWidth: 48,
            textAlign: 'center',
            fontSize: 13,
            fontWeight: 600,
          }}
        >
          {Math.round(zoom * 100)}%
        </span>

        <button
          type="button"
          onClick={() => changeZoom(0.1)}
          disabled={zoom >= 2}
          style={toolButtonStyle}
        >
          +
        </button>

        <button
          type="button"
          onClick={() => setZoom(1)}
          style={toolButtonStyle}
        >
          Vừa chiều rộng
        </button>

        <button
          type="button"
          onClick={toggleFullscreen}
          style={toolButtonStyle}
        >
          {isFullscreen ? 'Thoát toàn màn hình' : 'Toàn màn hình'}
        </button>
      </div>

      {/* Khu vực hiển thị PDF */}
      <div
        ref={scrollRef}
        style={{
          height: isFullscreen ? 'calc(100vh - 65px)' : '75vh',
          minHeight: 500,
          overflow: 'auto',
          padding: '24px 12px',
          background: '#e5e7eb',
        }}
      >
        {error ? (
          <div
            style={{
              textAlign: 'center',
              padding: 40,
              color: '#dc2626',
            }}
          >
            {error}
          </div>
        ) : (
          <Document
            key={fileUrl}
            file={fileUrl}
            onLoadSuccess={handleLoadSuccess}
            onLoadError={(err) => {
              console.error('PDF loading error:', err);
              setError('Không thể tải tài liệu PDF. Vui lòng thử lại.');
            }}
            loading={
              <div style={{ textAlign: 'center', padding: 40 }}>
                Đang tải tài liệu PDF...
              </div>
            }
            error={
              <div style={{ textAlign: 'center', padding: 40 }}>
                Không thể mở tài liệu PDF.
              </div>
            }
          >
            {Array.from(
              { length: Math.max(totalPages, 1) },
              (_, index) => {
                const pageNumber = index + 1;

                return (
                  <div
                    key={pageNumber}
                    data-page-number={pageNumber}
                    style={{
                      display: 'flex',
                      justifyContent: 'center',
                      marginBottom: 24,
                      scrollMarginTop: 12,
                    }}
                  >
                    <div
                      style={{
                        background: '#ffffff',
                        boxShadow: '0 2px 12px rgba(0,0,0,0.12)',
                        lineHeight: 0,
                      }}
                    >
                      <Page
                        pageNumber={pageNumber}
                        width={pageWidth}
                        // Không dựng lớp chữ để người đọc không bôi đen/copy được nội dung.
                        renderTextLayer={false}
                        renderAnnotationLayer={false}
                        loading={
                          <div
                            style={{
                              width: pageWidth,
                              height: 500,
                              display: 'flex',
                              justifyContent: 'center',
                              alignItems: 'center',
                            }}
                          >
                            Đang tải trang {pageNumber}...
                          </div>
                        }
                      />
                    </div>
                  </div>
                );
              }
            )}
          </Document>
        )}
      </div>
    </div>
  );
}

const toolButtonStyle: React.CSSProperties = {
  padding: '7px 12px',
  border: '1px solid #cbd5e1',
  borderRadius: 6,
  background: '#ffffff',
  color: '#334155',
  cursor: 'pointer',
  fontSize: 13,
};
