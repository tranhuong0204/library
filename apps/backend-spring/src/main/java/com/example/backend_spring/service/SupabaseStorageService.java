
package com.example.backend_spring.service;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SupabaseStorageService {

    private final S3Client supabaseS3Client;
    private final S3Presigner supabaseS3Presigner;

    @Value("${supabase.storage.bucket}")
    private String bucket;

    // Upload PDF
    public String uploadPdf(MultipartFile file) throws IOException {

        String objectKey = "documents/" +
                UUID.randomUUID() + ".pdf";

        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .contentType("application/pdf")
                .contentLength(file.getSize())
                .build();

        supabaseS3Client.putObject(
                request,
                RequestBody.fromInputStream(
                        file.getInputStream(),
                        file.getSize()
                )
        );

        return objectKey;
    }

    // Tạo URL đọc PDF có thời hạn 5 phút
    public String generateViewUrl(String objectKey) {

        GetObjectRequest getRequest =
                GetObjectRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .responseContentType("application/pdf")
                        .responseContentDisposition("inline")
                        .build();

        GetObjectPresignRequest presignRequest =
                GetObjectPresignRequest.builder()
                        .signatureDuration(Duration.ofMinutes(5))
                        .getObjectRequest(getRequest)
                        .build();

        return supabaseS3Presigner.presignGetObject(
                presignRequest
        ).url().toString();
    }


    public String generateDownloadUrl(String objectKey, String fileName) {

        GetObjectRequest getRequest = GetObjectRequest.builder()
                .bucket(bucket)
                .key(objectKey)
                .responseContentType("application/pdf")
                .responseContentDisposition(
                        "attachment; filename=\"" + fileName + "\""
                )
                .build();

        GetObjectPresignRequest presignRequest =
                GetObjectPresignRequest.builder()
                        .signatureDuration(Duration.ofMinutes(5))
                        .getObjectRequest(getRequest)
                        .build();

        return supabaseS3Presigner.presignGetObject(
                presignRequest
        ).url().toString();
    }


    // Xóa PDF
    public void deletePdf(String objectKey) {

        DeleteObjectRequest request =
                DeleteObjectRequest.builder()
                        .bucket(bucket)
                        .key(objectKey)
                        .build();

        supabaseS3Client.deleteObject(request);
    }
}
