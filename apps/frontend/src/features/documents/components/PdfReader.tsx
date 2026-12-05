
import { useState } from 'react';
import { Document, Page, pdfjs } from 'react-pdf';

import 'react-pdf/dist/Page/AnnotationLayer.css';
import 'react-pdf/dist/Page/TextLayer.css';

// Cấu hình PDF.js Worker
pdfjs.GlobalWorkerOptions.workerSrc = new URL(
  'pdfjs-dist/build/pdf.worker.min.mjs',
  import.meta.url,
).toString();

interface PdfReaderProps {
  fileUrl: string;
  userName?: string;
  userEmail?: string;
}

export default function PdfReader({
  fileUrl,
  userName,
  userEmail,
}: PdfReaderProps) {
  const [numPages, setNumPages] = useState<number>(0);
  const [pageNumber, setPageNumber] = useState<number>(1);
  const [scale, setScale] = useState<number>(1);

  const handleLoadSuccess = ({ numPages }: { numPages: number }) => {
    setNumPages(numPages);
    setPageNumber(1);
  };

  return (
    <div
      onContextMenu={(e) => e.preventDefault()}
      style={{
        width: '100%',
        background: '#e5e7eb',
        borderRadius: '12px',
        padding: '16px',
        overflow: 'auto',
      }}
    >
      {/* Thanh công cụ */}
      <div
        style={{
          display: 'flex',
          justifyContent: 'center',
          alignItems: 'center',
          gap: '12px',
          marginBottom: '16px',
          flexWrap: 'wrap',
        }}
      >
        <button
          disabled={pageNumber <= 1}
          onClick={() => setPageNumber((p) => p - 1)}
        >
          Trang trước
        </button>

        <span>
          Trang {pageNumber} / {numPages || '--'}
        </span>

        <button
          disabled={pageNumber >= numPages}
          onClick={() => setPageNumber((p) => p + 1)}
        >
          Trang sau
        </button>

        <button
          onClick={() => setScale((s) => Math.max(0.5, s - 0.1))}
        >
          -
        </button>

        <span>{Math.round(scale * 100)}%</span>

        <button
          onClick={() => setScale((s) => Math.min(2, s + 0.1))}
        >
          +
        </button>
      </div>

      {/* Nội dung PDF */}
      <div style={{ display: 'flex', justifyContent: 'center' }}>
        <Document
          file={fileUrl}
          onLoadSuccess={handleLoadSuccess}
          loading="Đang tải tài liệu..."
          error="Không thể tải tài liệu PDF."
        >
          <div style={{ position: 'relative' }}>
            <Page
              pageNumber={pageNumber}
              scale={scale}
              renderTextLayer
              renderAnnotationLayer={false}
            />

            {/* Watermark giao diện - sẽ hoàn thiện ở bước sau */}
            <div
              style={{
                position: 'absolute',
                inset: 0,
                pointerEvents: 'none',
                display: 'flex',
                alignItems: 'center',
                justifyContent: 'center',
                transform: 'rotate(-30deg)',
                color: 'rgba(120, 120, 120, 0.18)',
                fontSize: '22px',
                fontWeight: 700,
                textAlign: 'center',
                userSelect: 'none',
              }}
            >
              LIBRIA
              <br />
              {userName || userEmail || 'Tài liệu nội bộ'}
            </div>
          </div>
        </Document>
      </div>
    </div>
  );
}
