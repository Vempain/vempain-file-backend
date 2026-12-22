package fi.poltsi.vempain.file.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import fi.poltsi.vempain.common.metadata.ExifToolService;
import fi.poltsi.vempain.file.entity.FileEntity;
import fi.poltsi.vempain.file.entity.MetadataEntity;
import fi.poltsi.vempain.file.repository.ExportFileRepository;
import fi.poltsi.vempain.file.repository.MetadataRepository;
import fi.poltsi.vempain.file.repository.files.FileRepository;
import fi.poltsi.vempain.file.tools.FileTool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import static fi.poltsi.vempain.common.metadata.MetadataJson.extractOriginalDocumentId;
import static fi.poltsi.vempain.common.metadata.MetadataJson.metadataToJsonObject;

@Slf4j
@Service
@RequiredArgsConstructor
public class OriginalDocumentIdService {

    private static final String METADATA_GROUP = "XMP-xmpMM";
    private static final String METADATA_KEY = "OriginalDocumentID";

    private final FileRepository fileRepository;
    private final ExportFileRepository exportFileRepository;
    private final MetadataRepository metadataRepository;
    private final ExifToolService exifToolService;

    @Value("${vempain.original-root-directory}")
    private String originalRootDirectory;

    @Value("${vempain.export-root-directory}")
    private String exportRootDirectory;

    /**
     * Adds a document ID when metadata has none. A known database ID is preferred over generating a new value.
     */
    public DocumentIdMetadata ensureDocumentId(File file, String knownDocumentId) throws IOException {
        var metadata = exifToolService.readMetadataJson(file);
        if (metadata == null
            || metadata.isBlank()) {
            log.warn("No metadata is available to verify the original document ID in {}", file.getAbsolutePath());
            return new DocumentIdMetadata(knownDocumentId, metadata, false, false);
        }

        var metadataObject = metadataToJsonObject(metadata);
        if (metadataObject == null) {
            log.warn("Metadata could not be parsed while verifying the original document ID in {}", file.getAbsolutePath());
            return new DocumentIdMetadata(knownDocumentId, metadata, false, false);
        }

        var existingDocumentId = extractOriginalDocumentId(metadataObject);
        if (!isBlank(existingDocumentId)) {
            return new DocumentIdMetadata(existingDocumentId, metadata, false, true);
        }

        var documentId = isBlank(knownDocumentId) ? "xmp.did:" + UUID.randomUUID() : knownDocumentId;
        try {
            exifToolService.writeValue(file, METADATA_GROUP, METADATA_KEY, documentId);
            var updatedMetadata = exifToolService.readMetadataJson(file);
            var updatedObject = updatedMetadata == null ? null : metadataToJsonObject(updatedMetadata);
            var verifiedDocumentId = updatedObject == null ? null : extractOriginalDocumentId(updatedObject);
            if (!documentId.equals(verifiedDocumentId)) {
                throw new IOException("ExifTool did not persist the original document ID in " + file.getAbsolutePath());
            }
            return new DocumentIdMetadata(verifiedDocumentId, updatedMetadata, true, true);
        } catch (IOException e) {
            log.info("Unable to write original document ID to {}; retaining known ID if available: {}", file.getAbsolutePath(), e.getMessage());
            return new DocumentIdMetadata(knownDocumentId, metadata, false, false);
        }
    }

    /**
     * Verifies one registered original and its export, updating only metadata-derived database fields.
     */
    public void verifyRegisteredFile(long fileId) throws IOException {
        var file = fileRepository.findById(fileId)
            .orElse(null);
        if (file == null) {
            return;
        }
        verifyRegisteredFile(file);
    }

    /**
     * Ensures the original file's ID and returns the canonical value for its export.
     */
    public String ensureOriginalFileDocumentId(FileEntity file) throws IOException {
        var original = resolve(originalRootDirectory, file.getFilePath(), file.getFilename());
        if (!Files.isRegularFile(original.toPath())) {
            log.warn("Original file is unavailable while verifying document ID for file {}: {}", file.getId(), original);
            return file.getOriginalDocumentId();
        }
        var metadata = ensureDocumentId(original, file.getOriginalDocumentId());
        updateOriginalRecord(file, original, metadata);
        return metadata.documentId();
    }

    /**
     * Rechecks every registered file, allowing one unsupported or unavailable file to fail without stopping the run.
     */
    public void verifyAllRegisteredFiles() {
        for (var fileId : fileRepository.findAllIds()) {
            try {
                verifyRegisteredFile(fileId);
            } catch (Exception e) {
                log.warn("Failed to verify original document ID for file {}", fileId, e);
            }
        }
    }

    private void verifyRegisteredFile(FileEntity file) throws IOException {
        var documentId = ensureOriginalFileDocumentId(file);
        if (isBlank(documentId)) {
            return;
        }

        var export = exportFileRepository.findByFileId(file.getId())
            .orElse(null);
        if (export == null) {
            return;
        }

        var exported = resolve(exportRootDirectory, export.getFilePath(), export.getFilename());
        if (!Files.isRegularFile(exported.toPath())) {
            log.warn("Export file is unavailable while verifying document ID for file {}: {}", file.getId(), exported);
            return;
        }

        var exportMetadata = ensureDocumentId(exported, documentId);
        if (exportMetadata.metadata() == null
            || exportMetadata.metadata()
                .isBlank()) {
            return;
        }

        var sha256sum = FileTool.computeSha256(exported);
        if (sha256sum == null) {
            return;
        }
        var filesize = Files.size(exported.toPath());
        exportFileRepository.updateDocumentMetadata(export.getId(), sha256sum, filesize, exportMetadata.documentId());
        export.setSha256sum(sha256sum);
        export.setFilesize(filesize);
        export.setOriginalDocumentId(exportMetadata.documentId());
    }

    private void updateOriginalRecord(FileEntity file, File original, DocumentIdMetadata metadata) throws IOException {
        if (metadata.metadata() == null
            || metadata.metadata()
                .isBlank()) {
            return;
        }
        var sha256sum = FileTool.computeSha256(original);
        if (sha256sum == null) {
            return;
        }

        var filesize = Files.size(original.toPath());
        fileRepository.updateDocumentMetadata(file.getId(), sha256sum, filesize, metadata.documentId(), metadata.metadata());
        file.setSha256sum(sha256sum);
        file.setFilesize(filesize);
        file.setOriginalDocumentId(metadata.documentId());
        file.setMetadataRaw(metadata.metadata());
        if (!isBlank(metadata.documentId())) {
            var metadataRow = metadataRepository.findFirstByFileIdAndMetadataGroupAndMetadataKey(file.getId(), METADATA_GROUP, METADATA_KEY)
                .orElse(null);
            if (metadataRow == null) {
                metadataRow = MetadataEntity.builder()
                    .file(fileRepository.getReferenceById(file.getId()))
                    .metadataGroup(METADATA_GROUP)
                    .metadataKey(METADATA_KEY)
                    .metadataValue(metadata.documentId())
                    .build();
                metadataRepository.save(metadataRow);
            } else if (!Objects.equals(metadataRow.getMetadataValue(), metadata.documentId())) {
                metadataRow.setMetadataValue(metadata.documentId());
                metadataRepository.save(metadataRow);
            }
        }
    }

    private File resolve(String root, String filePath, String filename) {
        return Path.of(root)
            .resolve(filePath == null ? "" : filePath.replaceFirst("^/", ""))
            .resolve(filename)
            .toFile();
    }

    private boolean isBlank(String value) {
        return value == null
               || value.isBlank();
    }

    public record DocumentIdMetadata(String documentId, String metadata, boolean written, boolean verified) {}
}
