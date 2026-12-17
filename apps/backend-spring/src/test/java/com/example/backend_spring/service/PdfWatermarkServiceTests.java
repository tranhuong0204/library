package com.example.backend_spring.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PdfWatermarkServiceTests {

    private final PdfWatermarkService service = new PdfWatermarkService();

    @Test
    void stampsViewerAndBlocksPrintAndCopy() throws Exception {
        byte[] protectedPdf = service.watermarkAndProtect(
                samplePdf(2),
                new PdfWatermarkService.Viewer(42L, "Nguyễn Văn Đạt", "dat@example.com"),
                LocalDateTime.of(2026, 12, 15, 9, 30));

        // Mật khẩu người dùng rỗng: vẫn mở đọc được.
        try (PDDocument document = Loader.loadPDF(protectedPdf)) {
            assertTrue(document.isEncrypted());
            assertEquals(2, document.getNumberOfPages());

            AccessPermission permission = document.getCurrentAccessPermission();
            assertFalse(permission.canPrint());
            assertFalse(permission.canExtractContent());
            assertFalse(permission.canModify());

            assertEquals("42", document.getDocumentInformation().getCustomMetadataValue("LibriaViewerId"));
            assertEquals("dat@example.com",
                    document.getDocumentInformation().getCustomMetadataValue("LibriaViewerEmail"));

            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains(
                    "Nguoi mo: Nguyen Van Dat (dat@example.com, ID 42) luc 15/12/2026 09:30"), text);
        }
    }

    @Test
    void removesVietnameseAccentsForStandardFont() {
        assertEquals("Tran Thi Huong - Do", PdfWatermarkService.toWinAnsi("Trần Thị Hương - Đỗ"));
    }

    private static byte[] samplePdf(int pages) throws Exception {
        try (PDDocument document = new PDDocument()) {
            for (int i = 0; i < pages; i++) {
                document.addPage(new PDPage(PDRectangle.A4));
            }
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        }
    }
}
