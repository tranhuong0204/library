package com.example.backend_spring.service;

import com.example.backend_spring.exception.BadRequestException;
import com.example.backend_spring.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import software.amazon.awssdk.core.exception.SdkException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

/**
 * Lưu PDF tài liệu: ưu tiên Supabase, khi Supabase không phản hồi thì lưu trên máy chủ.
 * Thư mục cục bộ không nằm trong /uploads (công khai), nên bản gốc chỉ đọc được qua
 * endpoint /read có watermark.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentFileStorageService {

    static final String LOCAL_PREFIX = "local:";
    /** Sau một lần Supabase lỗi, bỏ qua Supabase khi upload trong khoảng này để upload không bị chậm. */
    static final Duration SUPABASE_COOLDOWN = Duration.ofMinutes(5);

    private final SupabaseStorageService supabaseStorageService;

    @Value("${app.document-storage.local-dir:storage}")
    private String localDir;

    private volatile Instant supabaseFailedAt;

    public static boolean isLocal(String storageKey) {
        return storageKey != null && storageKey.startsWith(LOCAL_PREFIX);
    }

    public String uploadPdf(MultipartFile file) {
        Instant failedAt = supabaseFailedAt;
        if (failedAt != null && Instant.now().isBefore(failedAt.plus(SUPABASE_COOLDOWN))) {
            validatePdf(file);
            return saveLocal(file);
        }
        try {
            String storageKey = supabaseStorageService.uploadPdf(file);
            supabaseFailedAt = null;
            return storageKey;
        } catch (SdkException e) {
            supabaseFailedAt = Instant.now();
            log.warn("Supabase upload failed, storing PDF on the server instead: {}", e.getMessage());
            return saveLocal(file);
        }
    }

    private void validatePdf(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File PDF không được để trống");
        }
        String name = file.getOriginalFilename();
        if (name == null || !name.toLowerCase().endsWith(".pdf")) {
            throw new IllegalArgumentException("Chỉ chấp nhận file PDF");
        }
    }

    public byte[] downloadFile(String storageKey) {
        if (!isLocal(storageKey)) {
            return supabaseStorageService.downloadFile(storageKey);
        }
        try {
            return Files.readAllBytes(resolveLocal(storageKey));
        } catch (IOException e) {
            throw new ResourceNotFoundException("Tệp tài liệu không còn tồn tại");
        }
    }

    public void deleteFile(String storageKey) {
        if (!isLocal(storageKey)) {
            try {
                supabaseStorageService.deleteFile(storageKey);
            } catch (SdkException e) {
                // Không chặn việc xoá/sửa tài liệu chỉ vì Supabase đang lỗi.
                log.warn("Cannot delete {} on Supabase, leaving it there: {}", storageKey, e.getMessage());
            }
            return;
        }
        try {
            Files.deleteIfExists(resolveLocal(storageKey));
        } catch (IOException e) {
            log.error("Cannot delete local PDF {}", storageKey, e);
        }
    }

    public String generateViewUrl(String storageKey) {
        if (isLocal(storageKey)) {
            throw new BadRequestException("Tài liệu đang lưu trên máy chủ, hãy mở bằng trình đọc.");
        }
        return supabaseStorageService.generateViewUrl(storageKey);
    }

    private String saveLocal(MultipartFile file) {
        String relative = "documents/" + UUID.randomUUID() + ".pdf";
        String storageKey = LOCAL_PREFIX + relative;
        try {
            Path target = resolveLocal(storageKey);
            Files.createDirectories(target.getParent());
            file.transferTo(target);
            return storageKey;
        } catch (IOException e) {
            throw new BadRequestException("Không thể lưu tệp PDF trên máy chủ.");
        }
    }

    private Path resolveLocal(String storageKey) {
        Path root = Path.of(localDir).toAbsolutePath().normalize();
        Path path = root.resolve(storageKey.substring(LOCAL_PREFIX.length())).normalize();
        if (!path.startsWith(root)) {
            throw new BadRequestException("Đường dẫn tệp không hợp lệ");
        }
        return path;
    }
}
