package fi.poltsi.vempain.file.service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import fi.poltsi.vempain.common.metadata.ExifToolService;
import fi.poltsi.vempain.file.entity.ImageFileEntity;
import fi.poltsi.vempain.file.repository.ExportFileRepository;
import fi.poltsi.vempain.file.repository.MetadataRepository;
import fi.poltsi.vempain.file.repository.files.FileRepository;
import fi.poltsi.vempain.file.tools.FileTool;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OriginalDocumentIdServiceUTC {

    @Mock
    private FileRepository fileRepository;
    @Mock
    private ExportFileRepository exportFileRepository;
    @Mock
    private MetadataRepository metadataRepository;
    @Mock
    private ExifToolService exifToolService;

    @Test
    void createsAndReadsBackAnXmpDocumentId(@TempDir Path tempDirectory) throws Exception {
        var file = Files.createFile(tempDirectory.resolve("photo.jpg"))
            .toFile();
        var writtenDocumentId = new AtomicReference<String>();
        when(exifToolService.readMetadataJson(file)).thenAnswer(invocation -> writtenDocumentId.get() == null ? "[{\"SourceFile\":\"photo.jpg\"}]"
                : "[{\"XMP-xmpMM\":{\"OriginalDocumentID\":\"" + writtenDocumentId.get() + "\"}}]");
        doAnswer(invocation -> {
            writtenDocumentId.set(invocation.getArgument(3));
            return null;
        }).when(exifToolService)
            .writeValue(eq(file), eq("XMP-xmpMM"), eq("OriginalDocumentID"), anyString());
        var service = service();

        var result = service.ensureDocumentId(file, null);

        assertThat(result.documentId()).startsWith("xmp.did:");
        assertThat(result.written()).isTrue();
        assertThat(result.verified()).isTrue();
        verify(exifToolService).writeValue(file, "XMP-xmpMM", "OriginalDocumentID", result.documentId());
    }

    @Test
    void keepsAnExistingMetadataIdInsteadOfReplacingIt(@TempDir Path tempDirectory) throws Exception {
        var file = Files.createFile(tempDirectory.resolve("known.jpg"))
            .toFile();
        when(exifToolService.readMetadataJson(file)).thenReturn("[{\"XMP-xmpMM\":{\"OriginalDocumentID\":\"camera-id\"}}]");

        var result = service().ensureDocumentId(file, "database-id");

        assertThat(result.documentId()).isEqualTo("camera-id");
        assertThat(result.verified()).isTrue();
        verify(exifToolService, never()).writeValue(any(), any(), any(), any());
    }

    @Test
    void retainsKnownIdWhenFormatCannotBeWritten(@TempDir Path tempDirectory) throws Exception {
        var file = Files.createFile(tempDirectory.resolve("unknown.txt"))
            .toFile();
        when(exifToolService.readMetadataJson(file)).thenReturn("[{\"SourceFile\":\"unknown.txt\"}]");
        doThrow(new IOException("unsupported format")).when(exifToolService)
            .writeValue(file, "XMP-xmpMM", "OriginalDocumentID", "known-id");

        var result = service().ensureDocumentId(file, "known-id");

        assertThat(result.documentId()).isEqualTo("known-id");
        assertThat(result.written()).isFalse();
        assertThat(result.verified()).isFalse();
    }

    @Test
    void continuesToTheNextFileWhenOneCannotBeRead(@TempDir Path tempDirectory) throws Exception {
        var root = Files.createDirectories(tempDirectory.resolve("original"));
        var firstPath = Files.createFile(root.resolve("first.txt"));
        var secondPath = Files.createFile(root.resolve("second.txt"));
        var first = ImageFileEntity.builder()
            .id(1L)
            .filePath("/")
            .filename(firstPath.getFileName()
                .toString())
            .build();
        var second = ImageFileEntity.builder()
            .id(2L)
            .filePath("/")
            .filename(secondPath.getFileName()
                .toString())
            .originalDocumentId("second-id")
            .sha256sum("stored-hash")
            .filesize(0L)
            .build();
        when(fileRepository.findAllIds()).thenReturn(List.of(1L, 2L));
        when(fileRepository.findById(1L)).thenReturn(Optional.of(first));
        when(fileRepository.findById(2L)).thenReturn(Optional.of(second));
        when(exifToolService.readMetadataJson(firstPath.toFile())).thenThrow(new IOException("not readable"));
        when(exifToolService.readMetadataJson(secondPath.toFile())).thenReturn("[{\"XMP-xmpMM\":{\"OriginalDocumentID\":\"second-id\"}}]");
        var service = service();
        ReflectionTestUtils.setField(service, "originalRootDirectory", root.toString());
        ReflectionTestUtils.setField(service, "exportRootDirectory", root.toString());

        service.verifyAllRegisteredFiles();

        verify(fileRepository).updateDocumentMetadata(eq(2L), eq(FileTool.computeSha256(secondPath.toFile())), eq(0L), eq("second-id"), any());
    }

    private OriginalDocumentIdService service() {
        return new OriginalDocumentIdService(fileRepository, exportFileRepository, metadataRepository, exifToolService);
    }
}
