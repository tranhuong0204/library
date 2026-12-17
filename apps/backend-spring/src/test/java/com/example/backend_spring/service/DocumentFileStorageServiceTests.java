package com.example.backend_spring.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.core.exception.SdkClientException;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DocumentFileStorageServiceTests {

    @TempDir
    Path tempDir;

    private final SupabaseStorageService supabase = mock(SupabaseStorageService.class);
    private final DocumentFileStorageService storage = new DocumentFileStorageService(supabase);

    private final MockMultipartFile pdf =
            new MockMultipartFile("file", "sach.pdf", "application/pdf", "%PDF-1.7 test".getBytes());

    @Test
    void storesPdfOnServerWhenSupabaseIsDown() throws Exception {
        ReflectionTestUtils.setField(storage, "localDir", tempDir.toString());
        when(supabase.uploadPdf(any())).thenThrow(SdkClientException.create("Supabase down"));

        String key = storage.uploadPdf(pdf);

        assertTrue(DocumentFileStorageService.isLocal(key));
        assertArrayEquals(pdf.getBytes(), storage.downloadFile(key));
        // Không nằm trong thư mục uploads công khai.
        assertTrue(Files.exists(tempDir.resolve(key.substring("local:".length()))));

        storage.deleteFile(key);
        assertFalse(Files.exists(tempDir.resolve(key.substring("local:".length()))));
    }

    @Test
    void skipsSupabaseForAWhileAfterItFails() {
        ReflectionTestUtils.setField(storage, "localDir", tempDir.toString());
        when(supabase.uploadPdf(any())).thenThrow(SdkClientException.create("Supabase down"));

        storage.uploadPdf(pdf);
        String second = storage.uploadPdf(pdf);

        assertTrue(DocumentFileStorageService.isLocal(second));
        verify(supabase, times(1)).uploadPdf(any());
    }

    @Test
    void deletingSupabaseFileDoesNotFailWhenSupabaseIsDown() {
        doThrow(SdkClientException.create("Supabase down")).when(supabase).deleteFile("documents/old.pdf");

        assertDoesNotThrow(() -> storage.deleteFile("documents/old.pdf"));
    }

    @Test
    void usesSupabaseWhenItWorks() {
        when(supabase.uploadPdf(any())).thenReturn("documents/abc.pdf");
        when(supabase.downloadFile("documents/abc.pdf")).thenReturn(new byte[] {1, 2});

        String key = storage.uploadPdf(pdf);

        assertEquals("documents/abc.pdf", key);
        assertArrayEquals(new byte[] {1, 2}, storage.downloadFile(key));
        storage.deleteFile(key);
        verify(supabase).deleteFile("documents/abc.pdf");
    }
}
