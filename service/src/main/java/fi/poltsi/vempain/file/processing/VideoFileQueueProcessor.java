package fi.poltsi.vempain.file.processing;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.UUID;

import org.bytedeco.javacv.FFmpegFrameGrabber;
import org.bytedeco.javacv.FFmpegFrameRecorder;
import org.bytedeco.javacv.Frame;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import fi.poltsi.vempain.common.api.FileTypeEnum;
import fi.poltsi.vempain.common.metadata.ExifToolService;
import fi.poltsi.vempain.file.configuration.VideoExportProperties;
import fi.poltsi.vempain.file.entity.ExportFileEntity;
import fi.poltsi.vempain.file.entity.FileProcessingQueueEntity;
import fi.poltsi.vempain.file.metrics.ToolMetrics;
import fi.poltsi.vempain.file.repository.ExportFileRepository;
import fi.poltsi.vempain.file.service.OriginalDocumentIdService;
import lombok.extern.slf4j.Slf4j;

import static fi.poltsi.vempain.common.metadata.MetadataJson.extractOriginalDocumentId;
import static fi.poltsi.vempain.common.metadata.MetadataJson.metadataToJsonObject;
import static fi.poltsi.vempain.file.tools.FileTool.computeSha256;
import static org.bytedeco.ffmpeg.global.avcodec.avcodec_find_encoder_by_name;

@Slf4j
@Service
public class VideoFileQueueProcessor implements FileQueueProcessor {

    private final ExportFileRepository exportFileRepository;
    private final VideoExportProperties properties;
    private final ExifToolService exifToolService;
    private final OriginalDocumentIdService originalDocumentIdService;

    @Value("${vempain.original-root-directory}")
    private String originalRootDirectory;
    @Value("${vempain.export-root-directory}")
    private String exportRootDirectory;

    @Autowired
    public VideoFileQueueProcessor(ExportFileRepository exportFileRepository, VideoExportProperties properties, ExifToolService exifToolService,
            OriginalDocumentIdService originalDocumentIdService) {
        this.exportFileRepository = exportFileRepository;
        this.properties = properties;
        this.exifToolService = exifToolService;
        this.originalDocumentIdService = originalDocumentIdService;
    }

    public VideoFileQueueProcessor(ExportFileRepository exportFileRepository, VideoExportProperties properties) {
        this(exportFileRepository, properties, null, null);
    }

    @Override
    public FileTypeEnum supportedType() {
        return FileTypeEnum.VIDEO;
    }

    @Override
    public void process(FileProcessingQueueEntity queueItem) throws Exception {
        var source = originalPath(queueItem);
        if (!Files.isRegularFile(source)) {
            throw new IllegalStateException("Video source does not exist: " + source);
        }
        if (exportFileRepository.findByFileId(queueItem.getFile()
            .getId())
            .isPresent()) {
            return;
        }

        var documentId = queueItem.getFile()
            .getOriginalDocumentId();
        if (originalDocumentIdService != null) {
            documentId = originalDocumentIdService.ensureOriginalFileDocumentId(queueItem.getFile());
        } else if (exifToolService != null) {
            documentId = ensureDocumentId(source, documentId);
        }
        if (documentId == null
            || documentId.isBlank()) {
            if (originalDocumentIdService != null) {
                throw new IllegalStateException("The video source does not have a writable original document ID: " + source);
            }
            documentId = "xmp.did:" + UUID.randomUUID();
            if (exifToolService == null) {
                throw new IllegalStateException("ExifTool is required to add an original document ID to generated video files");
            }
            documentId = ensureDocumentId(source, documentId);
        }
        if (documentId == null
            || documentId.isBlank()) {
            throw new IllegalStateException("The video source does not have a writable original document ID: " + source);
        }
        queueItem.getFile()
            .setOriginalDocumentId(documentId);

        var output = outputPath(queueItem);
        Files.createDirectories(output.getParent());
        var temporaryOutput = output.resolveSibling(output.getFileName() + ".tmp");
        Files.deleteIfExists(temporaryOutput);
        try {
            ToolMetrics.time(ToolMetrics.FFMPEG, () -> {
                encode(source, temporaryOutput);
                return null;
            });
            try {
                var exportedDocumentId = ensureDocumentId(temporaryOutput, documentId);
                if (!documentId.equals(exportedDocumentId)) {
                    throw new IllegalStateException("Failed to write the original document ID to generated video export: " + temporaryOutput);
                }
            } catch (IOException e) {
                log.warn("ExifTool could not write the original document ID to generated video export {}; the repair schedule will retry", temporaryOutput, e);
            }
            Files.move(temporaryOutput, output, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            var export = ExportFileEntity.builder()
                .file(queueItem.getFile())
                .filename(output.getFileName()
                    .toString())
                .filePath(queueItem.getFile()
                    .getFilePath())
                .mimetype(mimetype())
                .filesize(Files.size(output))
                .sha256sum(computeSha256(output.toFile()))
                .originalDocumentId(queueItem.getFile()
                    .getOriginalDocumentId())
                .created(Instant.now())
                .build();
            exportFileRepository.save(export);
        } finally {
            Files.deleteIfExists(temporaryOutput);
        }
    }

    private String ensureDocumentId(Path file, String documentId) throws Exception {
        var metadata = exifToolService.readMetadataJson(file.toFile());
        var jsonObject = metadata == null
                         || metadata.isBlank() ? null : metadataToJsonObject(metadata);
        var currentDocumentId = jsonObject == null ? null : extractOriginalDocumentId(jsonObject);
        if (documentId == null
            || documentId.isBlank()) {
            documentId = currentDocumentId;
        }
        if (documentId == null
            || documentId.isBlank()) {
            documentId = "xmp.did:" + UUID.randomUUID();
        }
        if (!documentId.equals(currentDocumentId)) {
            exifToolService.writeValue(file.toFile(), "XMP-xmpMM", "OriginalDocumentID", documentId);
            metadata = exifToolService.readMetadataJson(file.toFile());
            jsonObject = metadata == null
                         || metadata.isBlank() ? null : metadataToJsonObject(metadata);
            currentDocumentId = jsonObject == null ? null : extractOriginalDocumentId(jsonObject);
        }
        if (!documentId.equals(currentDocumentId)) {
            throw new IllegalStateException("ExifTool did not persist the original document ID in " + file);
        }
        return currentDocumentId;
    }

    private void encode(Path source, Path output) throws Exception {
        try (var grabber = new FFmpegFrameGrabber(source.toFile());
                var recorder = new FFmpegFrameRecorder(output.toString(), properties.getWidth(), properties.getHeight(), grabber.getAudioChannels())) {
            grabber.start();
            recorder.setFormat(properties.getContainer());
            recorder.setFrameRate(properties.getFps());
            recorder.setVideoCodec(videoCodecId(properties.getVideoCodec()));
            recorder.setVideoOption("crf", Integer.toString(properties.getQuality()));
            if (grabber.getAudioChannels() > 0) {
                recorder.setAudioCodec(codecId(properties.getAudioCodec()));
                recorder.setAudioBitrate(properties.getAudioBitrate());
            }
            recorder.start();
            Frame frame;
            while ((frame = grabber.grab()) != null) {
                recorder.record(frame);
            }
            recorder.stop();
            grabber.stop();
        }
    }

    private int codecId(String codecName) {
        var encoderName = "ogg".equalsIgnoreCase(codecName) ? "vorbis" : codecName;
        var codec = avcodec_find_encoder_by_name(encoderName);
        if (codec == null) {
            throw new IllegalArgumentException("Unknown FFmpeg codec: " + codecName);
        }
        return codec.id();
    }

    private int videoCodecId(String codecName) {
        try {
            return codecId(codecName);
        } catch (IllegalArgumentException exception) {
            if (!"libx264".equalsIgnoreCase(codecName)) {
                throw exception;
            }
            log.warn("Bundled JavaCV FFmpeg does not provide {}; falling back to mpeg4", codecName);
            return codecId("mpeg4");
        }
    }

    private Path originalPath(FileProcessingQueueEntity item) {
        return Path.of(originalRootDirectory)
            .resolve(normalize(item.getFile()
                .getFilePath()))
            .resolve(item.getFile()
                .getFilename());
    }

    private Path outputPath(FileProcessingQueueEntity item) {
        var sourceName = item.getFile()
            .getFilename();
        var dot = sourceName.lastIndexOf('.');
        var outputName = (dot > 0 ? sourceName.substring(0, dot) : sourceName) + "." + properties.getContainer();
        return Path.of(exportRootDirectory)
            .resolve(normalize(item.getFile()
                .getFilePath()))
            .resolve(outputName);
    }

    private String mimetype() {
        return switch (properties.getContainer()
            .toLowerCase()) {
            case "mkv" -> "video/x-matroska";
            case "ogv", "ogg" -> "video/ogg";
            default -> "video/"
                    + properties.getContainer()
                        .toLowerCase();
        };
    }

    private String normalize(String value) {
        if (value == null
            || value.isBlank()
            || "/".equals(value)) {
            return "";
        }
        return value.startsWith("/") ? value.substring(1) : value;
    }
}
