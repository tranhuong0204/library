package com.example.backend_spring.service;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.util.Matrix;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;

/**
 * Đóng dấu thông tin người mở lên từng trang PDF và khóa quyền in/copy/chỉnh sửa.
 * Watermark nằm trong nội dung trang nên vẫn còn khi người dùng chụp màn hình,
 * giúp truy vết nếu tài liệu bị phát tán.
 */
@Service
public class PdfWatermarkService {

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final float WATERMARK_OPACITY = 0.14f;
    private static final float FOOTER_OPACITY = 0.55f;

    private final SecureRandom random = new SecureRandom();

    public record Viewer(Long userId, String name, String email) { }

    public byte[] watermarkAndProtect(byte[] pdfBytes, Viewer viewer, LocalDateTime openedAt) throws IOException {
        String stamp = toWinAnsi(viewer.name() + " - " + viewer.email() + " - " + TIME_FORMAT.format(openedAt));
        String footer = toWinAnsi("LIBRIA - Tai lieu chi duoc doc truc tuyen. Nguoi mo: "
                + viewer.name() + " (" + viewer.email() + ", ID " + viewer.userId() + ") luc "
                + TIME_FORMAT.format(openedAt));

        try (PDDocument document = Loader.loadPDF(pdfBytes)) {
            // Bỏ mã hóa cũ (nếu file gốc có) để áp chính sách bảo vệ của LIBRIA.
            document.setAllSecurityToBeRemoved(true);

            PDType1Font font = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            for (PDPage page : document.getPages()) {
                stampPage(document, page, font, stamp, footer);
            }

            PDDocumentInformation info = document.getDocumentInformation();
            info.setCustomMetadataValue("LibriaViewerId", String.valueOf(viewer.userId()));
            info.setCustomMetadataValue("LibriaViewerName", toWinAnsi(viewer.name()));
            info.setCustomMetadataValue("LibriaViewerEmail", viewer.email());
            info.setCustomMetadataValue("LibriaOpenedAt", openedAt.toString());

            document.protect(readOnlyPolicy());

            ByteArrayOutputStream output = new ByteArrayOutputStream();
            document.save(output);
            return output.toByteArray();
        }
    }

    private void stampPage(PDDocument document, PDPage page, PDType1Font font, String stamp, String footer)
            throws IOException {
        PDRectangle box = page.getCropBox();
        float width = box.getWidth();
        float height = box.getHeight();

        float fontSize = Math.max(10f, Math.min(width, height) / 32f);
        float textWidth = font.getStringWidth(stamp) / 1000f * fontSize;
        float angle = (float) Math.atan2(height, width);
        float cos = (float) Math.cos(angle);
        float sin = (float) Math.sin(angle);
        float stepAlong = textWidth + fontSize * 4;
        float stepAcross = fontSize * 7;
        int reach = (int) Math.ceil(Math.hypot(width, height) / Math.min(stepAlong, stepAcross)) + 1;

        try (PDPageContentStream content = new PDPageContentStream(
                document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {

            PDExtendedGraphicsState watermarkState = new PDExtendedGraphicsState();
            watermarkState.setNonStrokingAlphaConstant(WATERMARK_OPACITY);
            content.saveGraphicsState();
            content.setGraphicsStateParameters(watermarkState);
            content.setNonStrokingColor(0.55f, 0.1f, 0.1f);

            // Lặp watermark chéo phủ toàn trang để không thể cắt bỏ một vùng nhỏ.
            float originX = box.getLowerLeftX() + width / 2;
            float originY = box.getLowerLeftY() + height / 2;
            for (int row = -reach; row <= reach; row++) {
                for (int col = -reach; col <= reach; col++) {
                    float x = originX + col * stepAlong * cos - row * stepAcross * sin;
                    float y = originY + col * stepAlong * sin + row * stepAcross * cos;
                    if (x < box.getLowerLeftX() - textWidth || x > box.getUpperRightX() + textWidth
                            || y < box.getLowerLeftY() - textWidth || y > box.getUpperRightY() + textWidth) {
                        continue;
                    }
                    content.beginText();
                    content.setFont(font, fontSize);
                    content.setTextMatrix(Matrix.getRotateInstance(angle, x, y));
                    content.showText(stamp);
                    content.endText();
                }
            }
            content.restoreGraphicsState();

            PDExtendedGraphicsState footerState = new PDExtendedGraphicsState();
            footerState.setNonStrokingAlphaConstant(FOOTER_OPACITY);
            content.saveGraphicsState();
            content.setGraphicsStateParameters(footerState);
            content.setNonStrokingColor(0.2f, 0.2f, 0.2f);

            float footerSize = Math.max(6f, Math.min(9f, width / 75f));
            float footerWidth = font.getStringWidth(footer) / 1000f * footerSize;
            float maxWidth = width - 24;
            if (footerWidth > maxWidth) {
                footerSize = footerSize * maxWidth / footerWidth;
                footerWidth = maxWidth;
            }
            content.beginText();
            content.setFont(font, footerSize);
            content.newLineAtOffset(box.getLowerLeftX() + (width - footerWidth) / 2, box.getLowerLeftY() + 8);
            content.showText(footer);
            content.endText();
            content.restoreGraphicsState();
        }
    }

    private StandardProtectionPolicy readOnlyPolicy() {
        AccessPermission permissions = new AccessPermission();
        permissions.setCanPrint(false);
        permissions.setCanPrintFaithful(false);
        permissions.setCanExtractContent(false);
        permissions.setCanExtractForAccessibility(false);
        permissions.setCanModify(false);
        permissions.setCanModifyAnnotations(false);
        permissions.setCanFillInForm(false);
        permissions.setCanAssembleDocument(false);
        permissions.setReadOnly();

        byte[] ownerPassword = new byte[24];
        random.nextBytes(ownerPassword);

        // Mật khẩu người dùng rỗng: ai có file vẫn mở đọc được, nhưng không có quyền in/copy.
        StandardProtectionPolicy policy = new StandardProtectionPolicy(
                HexFormat.of().formatHex(ownerPassword), "", permissions);
        policy.setEncryptionKeyLength(128);
        policy.setPreferAES(true);
        return policy;
    }

    /** Font chuẩn Helvetica chỉ hỗ trợ WinAnsi, nên bỏ dấu tiếng Việt và ký tự ngoài bảng mã. */
    static String toWinAnsi(String text) {
        if (text == null) {
            return "";
        }
        String noAccents = Normalizer.normalize(text.replace('đ', 'd').replace('Đ', 'D'), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return noAccents.replaceAll("[^\\x20-\\x7E]", "?");
    }
}
