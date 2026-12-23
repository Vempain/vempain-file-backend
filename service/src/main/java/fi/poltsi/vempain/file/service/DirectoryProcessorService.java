package fi.poltsi.vempain.file.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import org.hibernate.Hibernate;
import org.json.JSONObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import fi.poltsi.vempain.auth.entity.Acl;
import fi.poltsi.vempain.auth.exception.VempainAclException;
import fi.poltsi.vempain.auth.exception.VempainAuthenticationException;
import fi.poltsi.vempain.auth.exception.VempainRuntimeException;
import fi.poltsi.vempain.auth.service.AclService;
import fi.poltsi.vempain.auth.tools.AuthTools;
import fi.poltsi.vempain.common.api.FileTypeEnum;
import fi.poltsi.vempain.common.metadata.ExifToolService;
import fi.poltsi.vempain.file.api.response.ExportFileResponse;
import fi.poltsi.vempain.file.api.response.files.FileResponse;
import fi.poltsi.vempain.file.entity.ArchiveFileEntity;
import fi.poltsi.vempain.file.entity.AudioFileEntity;
import fi.poltsi.vempain.file.entity.BinaryFileEntity;
import fi.poltsi.vempain.file.entity.DataFileEntity;
import fi.poltsi.vempain.file.entity.DocumentFileEntity;
import fi.poltsi.vempain.file.entity.ExecutableFileEntity;
import fi.poltsi.vempain.file.entity.ExportFileEntity;
import fi.poltsi.vempain.file.entity.FileEntity;
import fi.poltsi.vempain.file.entity.FileGroupEntity;
import fi.poltsi.vempain.file.entity.FileTag;
import fi.poltsi.vempain.file.entity.FontFileEntity;
import fi.poltsi.vempain.file.entity.GpsLocationEntity;
import fi.poltsi.vempain.file.entity.IconFileEntity;
import fi.poltsi.vempain.file.entity.ImageFileEntity;
import fi.poltsi.vempain.file.entity.InteractiveFileEntity;
import fi.poltsi.vempain.file.entity.MetadataEntity;
import fi.poltsi.vempain.file.entity.MusicFileEntity;
import fi.poltsi.vempain.file.entity.TagEntity;
import fi.poltsi.vempain.file.entity.VectorFileEntity;
import fi.poltsi.vempain.file.entity.VideoFileEntity;
import fi.poltsi.vempain.file.repository.ExportFileRepository;
import fi.poltsi.vempain.file.repository.FileGroupRepository;
import fi.poltsi.vempain.file.repository.FileTagRepository;
import fi.poltsi.vempain.file.repository.GpsLocationRepository;
import fi.poltsi.vempain.file.repository.MetadataRepository;
import fi.poltsi.vempain.file.repository.TagRepository;
import fi.poltsi.vempain.file.repository.files.FileRepository;
import lombok.extern.slf4j.Slf4j;

import static fi.poltsi.vempain.common.metadata.MetadataJson.dateTimeParser;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractArchiveCompressionMethod;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractArchiveContentCount;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractArchiveIsEncrypted;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractArchiveUncompressedSize;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractAudioBitRate;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractAudioChannels;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractAudioCodec;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractAudioSampleRate;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractAudioVideoDuration;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractCreatorCountry;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractCreatorEmail;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractCreatorName;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractCreatorUrl;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractDescription;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractDocumentFormat;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractDocumentPageCount;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractFontFamily;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractFontStyle;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractFontWeight;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractFrameRate;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractGpsTime;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractIconIsScalable;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractImageColorDepth;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractImageDpi;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractImageResolution;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractLabel;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMimetype;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMusicAlbum;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMusicAlbumArtist;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMusicArtist;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMusicDescription;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMusicGenre;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMusicTitle;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMusicTrackNumber;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMusicTrackTotal;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractMusicYear;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractOriginalDateTime;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractOriginalDocumentId;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractOriginalSecondFraction;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractRightsHolder;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractRightsTerms;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractRightsUrl;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractSubjects;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractVectorLayersCount;
import static fi.poltsi.vempain.common.metadata.MetadataJson.extractXYResolution;
import static fi.poltsi.vempain.common.metadata.MetadataJson.hasMusicMetadata;
import static fi.poltsi.vempain.common.metadata.MetadataJson.metadataToJsonObject;
import static fi.poltsi.vempain.file.tools.FileMetadataTool.extractGpsData;
import static fi.poltsi.vempain.file.tools.FileMetadataTool.extractVideoCodec;
import static fi.poltsi.vempain.file.tools.FileTool.computeSha256;

@Slf4j
@Service
@SuppressWarnings({ "checkstyle:ParameterNumber", "checkstyle:CyclomaticComplexity", "checkstyle:MethodLength" })
public class DirectoryProcessorService {

    private final FileGroupRepository fileGroupRepository;
    private final FileRepository fileRepository;
    private final TagRepository tagRepository;
    private final MetadataRepository metadataRepository;
    private final FileTagRepository fileTagRepository;
    private final ExportFileRepository exportFileRepository;

    private final AclService aclService;
    private final ExportedFilesService exportedFilesService;
    private final FileProcessingQueueService fileProcessingQueueService;
    private final GpsLocationRepository gpsLocationRepository;
    private final ExifToolService exifToolService;
    private final OriginalDocumentIdService originalDocumentIdService;

    @Autowired
    public DirectoryProcessorService(FileGroupRepository fileGroupRepository, FileRepository fileRepository, TagRepository tagRepository,
            MetadataRepository metadataRepository, FileTagRepository fileTagRepository, ExportFileRepository exportFileRepository, AclService aclService,
            ExportedFilesService exportedFilesService, FileProcessingQueueService fileProcessingQueueService, GpsLocationRepository gpsLocationRepository,
            ExifToolService exifToolService, OriginalDocumentIdService originalDocumentIdService) {
        this.fileGroupRepository = fileGroupRepository;
        this.fileRepository = fileRepository;
        this.tagRepository = tagRepository;
        this.metadataRepository = metadataRepository;
        this.fileTagRepository = fileTagRepository;
        this.exportFileRepository = exportFileRepository;
        this.aclService = aclService;
        this.exportedFilesService = exportedFilesService;
        this.fileProcessingQueueService = fileProcessingQueueService;
        this.gpsLocationRepository = gpsLocationRepository;
        this.exifToolService = exifToolService;
        this.originalDocumentIdService = originalDocumentIdService;
    }

    /**
     * Keeps the pre-document-ID construction path used by focused unit tests source-compatible.
     */
    public DirectoryProcessorService(FileGroupRepository fileGroupRepository, FileRepository fileRepository, TagRepository tagRepository,
            MetadataRepository metadataRepository, FileTagRepository fileTagRepository, ExportFileRepository exportFileRepository, AclService aclService,
            ExportedFilesService exportedFilesService, FileProcessingQueueService fileProcessingQueueService, GpsLocationRepository gpsLocationRepository,
            ExifToolService exifToolService) {
        this(fileGroupRepository, fileRepository, tagRepository, metadataRepository, fileTagRepository, exportFileRepository, aclService, exportedFilesService,
                fileProcessingQueueService, gpsLocationRepository, exifToolService, null);
    }

    /**
     * Keeps the small legacy unit-test construction path source-compatible.
     */
    public DirectoryProcessorService(FileGroupRepository fileGroupRepository, FileRepository fileRepository, TagRepository tagRepository,
            MetadataRepository metadataRepository, FileTagRepository fileTagRepository, ExportFileRepository exportFileRepository, AclService aclService,
            ExportedFilesService exportedFilesService, GpsLocationRepository gpsLocationRepository, ExifToolService exifToolService) {
        this(fileGroupRepository, fileRepository, tagRepository, metadataRepository, fileTagRepository, exportFileRepository, aclService, exportedFilesService,
                null, gpsLocationRepository, exifToolService, null);
    }

    @Value("${vempain.original-root-directory}")
    private String originalRootDirectory;

    @Value("${vempain.export-root-directory}")
    private String exportRootDirectory;

    @Transactional
    protected List<Long> processOriginalDirectory(Path leafDir, StringBuilder errorMessage, ArrayList<String> failedFiles,
            ArrayList<FileResponse> successfulFileResponses) {
        return processOriginalDirectory(leafDir, errorMessage, failedFiles, successfulFileResponses, ScanRecorder.NONE);
    }

    @Transactional
    protected List<Long> processOriginalDirectory(Path leafDir, StringBuilder errorMessage, ArrayList<String> failedFiles,
            ArrayList<FileResponse> successfulFileResponses, ScanRecorder recorder) {
        var resultList = new ArrayList<Long>(2);
        resultList.add(0L); // scannedFilesCount
        resultList.add(0L); // newFilesCount
        var files = leafDir.toFile()
            .listFiles();

        if (files == null
            || files.length == 0) {
            log.warn("Directory is empty: {}", leafDir);
            return resultList;
        }

        // Check if the file group already exists
        var relativeDirectory = computeRelativeFilePath(originalRootDirectory, leafDir.toFile());
        var groupName = leafDir.getFileName()
            .toString();

        FileGroupEntity fileGroup;
        var optionalExistingGroup = fileGroupRepository.findByPathAndGroupName(relativeDirectory, groupName);

        if (optionalExistingGroup.isPresent()) {
            log.debug("File group already exists for path {} and group name {}, using existing group", relativeDirectory, groupName);
            // If it exists, we use the existing one
            fileGroup = optionalExistingGroup.get();
        } else {
            fileGroup = fileGroupRepository.save(FileGroupEntity.builder()
                .path(relativeDirectory)
                .groupName(groupName)
                .description("")
                .build());
            recorder.fileGroupCreated(fileGroup);
        }

        for (var file : files) {
            recorder.checkpoint();
            resultList.set(0, resultList.getFirst() + 1); // Increment scannedFilesCount
            // A file that exists already is refreshed in place and cannot be reverted; only genuinely new files are reported
            var existedBefore = fileRepository.findByFilePathAndFilename(relativeDirectory, file.getName())
                .isPresent();
            var failed = false;

            try {
                var processed = processOriginalFile(file, fileGroup);

                if (processed != null
                    && processed) {
                    resultList.set(1, resultList.get(1) + 1); // Increment newFilesCount
                    // Retrieve the saved FileEntity and convert it to FileResponse.
                    var optionalFileEntity = fileRepository.findByFilePathAndFilename(relativeDirectory, file.getName());

                    if (optionalFileEntity.isPresent()) {
                        if (!existedBefore) {
                            recorder.fileCreated(optionalFileEntity.get());
                        }
                        // First we reset the metadataRaw field to null so that it slims down the response size.
                        var fileResponse = optionalFileEntity.get()
                            .toResponse();
                        fileResponse.setMetadataRaw(null);
                        successfulFileResponses.add(fileResponse);
                    }
                } else if (processed != null) {
                    failedFiles.add(file.getName());
                    failed = true;
                }
            } catch (IOException e) {
                log.error("Error processing file: {}", file.getAbsolutePath(), e);
                errorMessage.append("Unable to process file ")
                    .append(file.getName())
                    .append("\n");
                failed = true;
            }
            recorder.fileScanned(relativeDirectory + "/" + file.getName(), failed);
        }

        return resultList;
    }

    private FileEntity createFileEntity(FileTypeEnum fileTypeEnum, File file, String mimetype, JSONObject jsonObject, String metadata, String relativeFilePath,
            String documentId) {
        var userId = 0L;

        try {
            userId = AuthTools.getCurrentUserId();
        } catch (VempainAuthenticationException e) {
            log.error("Failed to get current user ID, cannot create file entity for file: {}", file.getName(), e);
            return null;
        }

        if (userId < 1) {
            log.error("Retrieved user ID is illegal: {}", file.getName());
            return null;
        }

        var sha256sum = computeSha256(file);

        var description = extractDescription(jsonObject);
        var originalDateTimeString = extractOriginalDateTime(jsonObject);
        var originalDateTime = dateTimeParser(originalDateTimeString);
        var originalSecondFraction = extractOriginalSecondFraction(jsonObject);
        var metadataDocumentId = extractOriginalDocumentId(jsonObject);
        var originalDocumentId = isBlank(documentId) ? metadataDocumentId : documentId;
        var rightsHolder = extractRightsHolder(jsonObject);
        var rightsTerms = extractRightsTerms(jsonObject);
        var rightsUrl = extractRightsUrl(jsonObject);
        var creatorName = extractCreatorName(jsonObject);
        var creatorEmail = extractCreatorEmail(jsonObject);
        var creatorCountry = extractCreatorCountry(jsonObject);
        var creatorUrl = extractCreatorUrl(jsonObject);
        var gpsData = extractGpsData(jsonObject);
        var gpsTimestamp = extractGpsTime(jsonObject);

        // Handle GPS data safely: only persist / associate if required coordinate fields exist.
        boolean hasRequired = gpsData.getLatitude() != null
                              && gpsData.getLatitudeRef() != null
                              && gpsData.getLongitude() != null
                              && gpsData.getLongitudeRef() != null;

        if (hasRequired) {
            // Look up existing GPS entry
            var optionalExistingGps = gpsLocationRepository.findByLatitudeAndLatitudeRefAndLongitudeAndLongitudeRef(gpsData.getLatitude(),
                    gpsData.getLatitudeRef(), gpsData.getLongitude(), gpsData.getLongitudeRef());

            if (optionalExistingGps.isEmpty()) {
                log.debug("Persisting new GPS data for file: {}", file.getName());
                gpsData = gpsLocationRepository.save(gpsData);
            } else {
                var existingGps = optionalExistingGps.get();
                boolean updateExisting = false;

                // Enrich existing GPS record with newly available location fields
                if (gpsData.getCountry() != null
                    && existingGps.getCountry() == null) {
                    existingGps.setCountry(gpsData.getCountry());
                    updateExisting = true;
                }
                if (gpsData.getCity() != null
                    && existingGps.getCity() == null) {
                    existingGps.setCity(gpsData.getCity());
                    updateExisting = true;
                }
                if (gpsData.getState() != null
                    && existingGps.getState() == null) {
                    existingGps.setState(gpsData.getState());
                    updateExisting = true;
                }
                if (gpsData.getStreet() != null
                    && existingGps.getStreet() == null) {
                    existingGps.setStreet(gpsData.getStreet());
                    updateExisting = true;
                }
                if (gpsData.getSubLocation() != null
                    && existingGps.getSubLocation() == null) {
                    existingGps.setSubLocation(gpsData.getSubLocation());
                    updateExisting = true;
                }

                if (updateExisting) {
                    gpsData = gpsLocationRepository.save(existingGps);
                    log.debug("Updated existing GPS data with new location info (id={}): {}", existingGps.getId(), existingGps);
                } else {
                    gpsData = existingGps;
                    log.debug("Using existing GPS data (id={}): {}", existingGps.getId(), existingGps);
                }
            }
        } else {
            // Missing required coordinate fields -> do not associate transient instance
            log.debug("GPS data missing required coordinate fields, skipping association for file: {}", file.getName());
            gpsData = null;
        }

        if (originalDocumentId != null) {
            var existingFile = fileRepository.findByOriginalDocumentId(originalDocumentId);

            if (existingFile != null) {
                log.warn("File with the same original document ID already exists in the database: {} as file file: {} / {}", originalDocumentId,
                        existingFile.getFilePath(), existingFile.getFilename());
                return null;
            }
        }

        Acl fileEntityAcl;

        try {
            fileEntityAcl = aclService.createUniqueAcl(userId, null, true, true, true, true);
        } catch (VempainAclException e) {
            throw new VempainRuntimeException();
        }

        // Instantiate the correct subclass (no common field setting here)
        FileEntity entity = switch (fileTypeEnum) {
            case ARCHIVE -> new ArchiveFileEntity();
            case AUDIO -> new AudioFileEntity();
            case BINARY -> new BinaryFileEntity();
            case DATA -> new DataFileEntity();
            case DOCUMENT -> new DocumentFileEntity();
            case EXECUTABLE -> new ExecutableFileEntity();
            case FONT -> new FontFileEntity();
            case ICON -> new IconFileEntity();
            case IMAGE -> new ImageFileEntity();
            case INTERACTIVE -> new InteractiveFileEntity();
            case MUSIC -> new MusicFileEntity();
            case THUMB, UNKNOWN -> throw new IllegalArgumentException("Unsupported file type for file: " + file.getName());
            case VECTOR -> new VectorFileEntity();
            case VIDEO -> new VideoFileEntity();
        };

        // Preserve original externalFileId logic (IMAGE had a dash, others not)
        String externalFileId = (fileTypeEnum == FileTypeEnum.IMAGE) ? fileTypeEnum + "-" + sha256sum : fileTypeEnum + sha256sum;

        // Populate shared FileEntity fields once
        entity.setAclId(fileEntityAcl.getAclId());
        entity.setCreated(Instant.now());
        entity.setCreator(userId);
        entity.setCreatorCountry(creatorCountry);
        entity.setCreatorEmail(creatorEmail);
        entity.setCreatorName(creatorName);
        entity.setCreatorUrl(creatorUrl);
        entity.setDescription(description);
        entity.setExternalFileId(externalFileId);
        entity.setFilePath(relativeFilePath);
        entity.setFileType(fileTypeEnum);
        entity.setFilename(file.getName());
        entity.setFilesize(file.length());
        entity.setGpsLocation(gpsData);
        entity.setGpsTimestamp(gpsTimestamp);
        entity.setMetadataRaw(metadata);
        entity.setMimetype(mimetype);
        entity.setOriginalDatetime(originalDateTime);
        entity.setOriginalDocumentId(originalDocumentId);
        entity.setOriginalSecondFraction(originalSecondFraction);
        entity.setRightsHolder(rightsHolder);
        entity.setRightsTerms(rightsTerms);
        entity.setRightsUrl(rightsUrl);
        entity.setSha256sum(sha256sum);

        return entity;
    }

    private OriginalDocumentIdService.DocumentIdMetadata ensureDocumentId(File file, String knownDocumentId) throws IOException {
        if (originalDocumentIdService != null) {
            return originalDocumentIdService.ensureDocumentId(file, knownDocumentId);
        }

        var metadata = exifToolService.readMetadataJson(file);
        var metadataObject = metadata == null
                             || metadata.isBlank() ? null : metadataToJsonObject(metadata);
        var documentId = metadataObject == null ? null : extractOriginalDocumentId(metadataObject);
        return new OriginalDocumentIdService.DocumentIdMetadata(isBlank(documentId) ? knownDocumentId : documentId, metadata, false, !isBlank(documentId));
    }

    private boolean isBlank(String value) {
        return value == null
               || value.isBlank();
    }

    // Helper to safely link a persisted file to its group
    private void linkFileToGroup(FileEntity entity, FileGroupEntity group) {
        if (group.getFiles() == null) {
            group.setFiles(new ArrayList<>());
        }
        if (entity.getFileGroups() == null) {
            entity.setFileGroups(new HashSet<>());
        }
        // Owning side: FileGroupEntity.files
        group.getFiles()
            .add(entity);
        entity.getFileGroups()
            .add(group);
        // Persist join table row
        fileGroupRepository.save(group);
    }

    @Transactional
    protected Boolean processOriginalFile(File file, FileGroupEntity fileGroup) throws IOException {
        log.debug("Processing file: {}", file.getAbsolutePath());

        var relativeFilePath = computeRelativeFilePath(originalRootDirectory, file);

        // Check first if it already exists in the database
        log.debug("Checking if file already exists in the database: {} in path {}", file.getName(), relativeFilePath);
        var optionalExistingFile = fileRepository.findByFilePathAndFilename(relativeFilePath, file.getName());
        var existingFile = optionalExistingFile.orElse(null);
        var knownDocumentId = existingFile == null ? null : existingFile.getOriginalDocumentId();
        OriginalDocumentIdService.DocumentIdMetadata documentMetadata;
        try {
            documentMetadata = ensureDocumentId(file, knownDocumentId);
        } catch (IOException e) {
            log.error("Failed to extract metadata for file: {}", file.getAbsolutePath(), e);
            return Boolean.FALSE;
        }
        var metadata = documentMetadata.metadata();

        if (metadata == null
            || metadata.isBlank()) {
            log.error("Failed to extract metadata from file: {}", file.getAbsolutePath());
            return Boolean.FALSE;
        }

        var jsonObject = metadataToJsonObject(metadata);
        if (jsonObject == null) {
            log.error("Failed to convert metadata from string to JSON object: {}", metadata);
            return Boolean.FALSE;
        }

        var sha256sum = computeSha256(file);
        if (sha256sum == null) {
            return Boolean.FALSE;
        }

        if (existingFile != null) {
            log.warn("File already exists in the database: {} in path {}, skipping", file.getName(), relativeFilePath);
            // Next check if the sha256sum matches
            if (existingFile.getSha256sum()
                .equals(sha256sum)) {
                if (!Objects.equals(existingFile.getOriginalDocumentId(), documentMetadata.documentId())
                    || documentMetadata.written()) {
                    refreshExistingOriginalFile(existingFile, file);
                }
                log.debug("File has already been scanned to the database: {}", file.getName());
                return null;
            } else {
                log.debug("Refreshing existing original file with changed content: {} / {}", relativeFilePath, file.getName());
                return refreshExistingOriginalFile(existingFile, file);
            }
        }

        var mimetype = Files.probeContentType(file.toPath());
        log.debug("Probed MIME type: {}", mimetype);

        if (mimetype == null) {
            log.warn("Could not determine MIME type for file: {} by probing. Using exiftool to probe it", file.getName());
            mimetype = extractMimetype(jsonObject);

            if (mimetype == null) {
                mimetype = inferMimetypeFromFilename(file);
                if (mimetype == null) {
                    log.error("Failed to determine MIME type for file: {}", file.getName());
                    return Boolean.FALSE;
                }
            }
        }

        var fileTypeEnum = FileTypeEnum.getFileTypeByMimetype(mimetype);
        log.debug("Determined file type: {}", fileTypeEnum);

        // Upgrade AUDIO to MUSIC if the file has music-specific metadata
        if (fileTypeEnum == FileTypeEnum.AUDIO
            && hasMusicMetadata(jsonObject)) {
            log.debug("Audio file has music metadata, upgrading type to MUSIC: {}", file.getName());
            fileTypeEnum = FileTypeEnum.MUSIC;
        }

        if (fileTypeEnum == FileTypeEnum.THUMB) {
            log.debug("Remapping generated thumbnail MIME type to IMAGE: {}", file.getName());
            fileTypeEnum = FileTypeEnum.IMAGE;
        }

        if (fileTypeEnum == FileTypeEnum.UNKNOWN) {
            log.warn("Unsupported file type: {}", file.getName());
            return Boolean.FALSE;
        }

        var fileEntity = createFileEntity(fileTypeEnum, file, mimetype, jsonObject, metadata, relativeFilePath, documentMetadata.documentId());

        if (fileEntity == null) {
            log.warn("Can not create file entity for file: {}", file.getName());
            return Boolean.FALSE;
        }

        switch (fileTypeEnum) {
            case ARCHIVE -> {
                var archiveFile = (ArchiveFileEntity) fileEntity;
                archiveFile.setCompressionMethod(extractArchiveCompressionMethod(jsonObject));
                archiveFile.setUncompressedSize(extractArchiveUncompressedSize(jsonObject));
                archiveFile.setContentCount(extractArchiveContentCount(jsonObject));
                archiveFile.setIsEncrypted(extractArchiveIsEncrypted(jsonObject));
                fileRepository.save(archiveFile);
                linkFileToGroup(archiveFile, fileGroup);
            }
            case AUDIO -> {
                var audioFile = (AudioFileEntity) fileEntity;
                audioFile.setDuration(extractAudioVideoDuration(jsonObject));
                audioFile.setBitRate(extractAudioBitRate(jsonObject, file.length()));
                audioFile.setSampleRate(extractAudioSampleRate(jsonObject));
                audioFile.setCodec(extractAudioCodec(jsonObject));
                audioFile.setChannels(extractAudioChannels(jsonObject));
                fileRepository.save(audioFile);
                linkFileToGroup(audioFile, fileGroup);
            }
            case MUSIC -> {
                var musicFile = (MusicFileEntity) fileEntity;
                musicFile.setDuration(extractAudioVideoDuration(jsonObject));
                musicFile.setBitRate(extractAudioBitRate(jsonObject, file.length()));
                musicFile.setSampleRate(extractAudioSampleRate(jsonObject));
                musicFile.setCodec(extractAudioCodec(jsonObject));
                musicFile.setChannels(extractAudioChannels(jsonObject));
                musicFile.setArtist(extractMusicArtist(jsonObject));
                musicFile.setAlbumArtist(extractMusicAlbumArtist(jsonObject));
                musicFile.setAlbum(extractMusicAlbum(jsonObject));
                musicFile.setYear(extractMusicYear(jsonObject));
                musicFile.setTrackName(extractMusicTitle(jsonObject));
                musicFile.setTrackNumber(extractMusicTrackNumber(jsonObject));
                musicFile.setTrackTotal(extractMusicTrackTotal(jsonObject));
                musicFile.setGenre(extractMusicGenre(jsonObject));
                musicFile.setDescription(extractMusicDescription(jsonObject));
                fileRepository.save(musicFile);
                linkFileToGroup(musicFile, fileGroup);
            }
            case BINARY -> {
                var binary = (BinaryFileEntity) fileEntity;
                // Try to infer software name from metadata label or fallback to null
                var label = extractLabel(jsonObject);
                binary.setSoftwareName(label);
                binary.setSoftwareMajorVersion(parseMajorVersionFromText(label != null ? label : file.getName()));
                fileRepository.save(binary);
                linkFileToGroup(binary, fileGroup);
            }
            case DATA -> {
                var data = (DataFileEntity) fileEntity;
                data.setDataStructure(determineDataStructure(mimetype));
                fileRepository.save(data);
                linkFileToGroup(data, fileGroup);
            }
            case DOCUMENT -> {
                var documentFile = (DocumentFileEntity) fileEntity;
                documentFile.setPageCount(extractDocumentPageCount(jsonObject));
                documentFile.setFormat(extractDocumentFormat(jsonObject));
                fileRepository.save(documentFile);
                linkFileToGroup(documentFile, fileGroup);
            }
            case EXECUTABLE -> {
                var exe = (ExecutableFileEntity) fileEntity;
                var os = determineOperatingSystems(mimetype, file.getName());
                exe.setOperatingSystems(os);
                exe.setScript(isScript(mimetype, file.getName()));
                fileRepository.save(exe);
                linkFileToGroup(exe, fileGroup);
            }
            case FONT -> {
                var fontFile = (FontFileEntity) fileEntity;
                fontFile.setFontFamily(extractFontFamily(jsonObject));
                fontFile.setWeight(extractFontWeight(jsonObject));
                fontFile.setStyle(extractFontStyle(jsonObject));
                fileRepository.save(fontFile);
                linkFileToGroup(fontFile, fileGroup);
            }
            case ICON -> {
                var iconFile = (IconFileEntity) fileEntity;
                var res = extractXYResolution(jsonObject);
                iconFile.setWidth(res.width);
                iconFile.setHeight(res.height);
                iconFile.setIsScalable(extractIconIsScalable(jsonObject));
                fileRepository.save(iconFile);
                linkFileToGroup(iconFile, fileGroup);
            }
            case IMAGE -> {
                var imageFile = (ImageFileEntity) fileEntity;
                log.debug("Extracting resolution and metadata for image file: {}", file);
                var res = extractImageResolution(jsonObject);

                if (res != null) {
                    imageFile.setWidth(res.width);
                    imageFile.setHeight(res.height);
                }

                imageFile.setColorDepth(extractImageColorDepth(jsonObject));
                imageFile.setDpi(extractImageDpi(jsonObject));
                imageFile.setGroupLabel(extractLabel(jsonObject));
                fileRepository.save(imageFile);
                linkFileToGroup(imageFile, fileGroup);
            }
            case INTERACTIVE -> {
                var inter = (InteractiveFileEntity) fileEntity;
                inter.setTechnology(determineInteractiveTechnology(mimetype));
                fileRepository.save(inter);
                linkFileToGroup(inter, fileGroup);
            }
            case VECTOR -> {
                var vectorFile = (VectorFileEntity) fileEntity;
                var res = extractXYResolution(jsonObject);
                vectorFile.setWidth(res.width);
                vectorFile.setHeight(res.height);
                vectorFile.setLayersCount(extractVectorLayersCount(jsonObject));
                fileRepository.save(vectorFile);
                linkFileToGroup(vectorFile, fileGroup);
            }
            case VIDEO -> {
                var videoFile = (VideoFileEntity) fileEntity;
                var res = extractXYResolution(jsonObject);
                videoFile.setWidth(res.width);
                videoFile.setHeight(res.height);
                videoFile.setFrameRate(extractFrameRate(jsonObject));
                videoFile.setDuration(extractAudioVideoDuration(jsonObject));
                videoFile.setCodec(extractVideoCodec(file));
                fileRepository.save(videoFile);
                linkFileToGroup(videoFile, fileGroup);
            }
            default -> {
                return Boolean.FALSE;
            }
        }

        saveTags(jsonObject, fileEntity);
        processMetadata(jsonObject, fileEntity);

        if (fileProcessingQueueService != null) {
            fileProcessingQueueService.enqueueIfNotExported(fileEntity);
        }

        return Boolean.TRUE;
    }

    @Transactional
    public boolean refreshExistingOriginalFile(FileEntity existingFile, File file) throws IOException {
        if (existingFile == null
            || file == null
            || !file.exists()) {
            return false;
        }
        existingFile = Hibernate.unproxy(existingFile, FileEntity.class);

        OriginalDocumentIdService.DocumentIdMetadata documentMetadata;
        try {
            documentMetadata = ensureDocumentId(file, existingFile.getOriginalDocumentId());
        } catch (IOException e) {
            log.error("Failed to extract metadata for updated file: {}", file.getAbsolutePath(), e);
            return false;
        }
        var metadata = documentMetadata.metadata();

        if (metadata == null
            || metadata.isBlank()) {
            log.warn("Updated file metadata was empty: {}", file.getAbsolutePath());
            return false;
        }

        var jsonObject = metadataToJsonObject(metadata);
        if (jsonObject == null) {
            log.warn("Updated file metadata could not be parsed: {}", file.getAbsolutePath());
            return false;
        }

        var mimetype = Files.probeContentType(file.toPath());
        if (mimetype == null) {
            mimetype = extractMimetype(jsonObject);
        }
        if (mimetype == null) {
            mimetype = inferMimetypeFromFilename(file);
        }
        if (mimetype == null) {
            return false;
        }

        var resolvedType = FileTypeEnum.getFileTypeByMimetype(mimetype);
        if (resolvedType == FileTypeEnum.UNKNOWN
            || resolvedType != existingFile.getFileType()) {
            log.warn("Skipping update for file {} because type changed/unknown (existing={}, resolved={})", file.getName(), existingFile.getFileType(),
                    resolvedType);
            return false;
        }

        var gpsData = extractGpsData(jsonObject);
        var resolvedGps = resolveGpsLocation(gpsData, file.getName());
        var sha256sum = computeSha256(file);
        if (sha256sum == null) {
            return false;
        }
        var relativePath = computeRelativeFilePath(originalRootDirectory, file);

        existingFile.setFilename(file.getName());
        existingFile.setFilePath(relativePath);
        existingFile.setFilesize(Files.size(file.toPath()));
        existingFile.setSha256sum(sha256sum);
        existingFile.setMimetype(mimetype);
        existingFile.setMetadataRaw(metadata);
        existingFile.setDescription(extractDescription(jsonObject));
        existingFile.setOriginalDatetime(dateTimeParser(extractOriginalDateTime(jsonObject)));
        existingFile.setOriginalSecondFraction(extractOriginalSecondFraction(jsonObject));
        existingFile.setOriginalDocumentId(isBlank(documentMetadata.documentId()) ? extractOriginalDocumentId(jsonObject) : documentMetadata.documentId());
        existingFile.setRightsHolder(extractRightsHolder(jsonObject));
        existingFile.setRightsTerms(extractRightsTerms(jsonObject));
        existingFile.setRightsUrl(extractRightsUrl(jsonObject));
        existingFile.setCreatorName(extractCreatorName(jsonObject));
        existingFile.setCreatorEmail(extractCreatorEmail(jsonObject));
        existingFile.setCreatorCountry(extractCreatorCountry(jsonObject));
        existingFile.setCreatorUrl(extractCreatorUrl(jsonObject));
        existingFile.setGpsTimestamp(extractGpsTime(jsonObject));
        existingFile.setGpsLocation(resolvedGps);

        updateTypeSpecificFields(existingFile, file, jsonObject, mimetype);
        fileRepository.save(existingFile);

        var existingMetadata = metadataRepository.findByFile(existingFile);
        if (!existingMetadata.isEmpty()) {
            metadataRepository.deleteAll(existingMetadata);
        }
        var existingFileTags = fileTagRepository.findByFile(existingFile);
        if (!existingFileTags.isEmpty()) {
            fileTagRepository.deleteAll(existingFileTags);
        }

        saveTags(jsonObject, existingFile);
        processMetadata(jsonObject, existingFile);
        if (originalDocumentIdService != null) {
            try {
                originalDocumentIdService.verifyRegisteredFile(existingFile.getId());
            } catch (IOException e) {
                log.warn("Failed to verify export metadata for refreshed file {}", existingFile.getId(), e);
            }
        }
        return true;
    }

    private GpsLocationEntity resolveGpsLocation(GpsLocationEntity gpsData, String fileName) {
        if (gpsData == null) {
            return null;
        }

        boolean hasRequired = gpsData.getLatitude() != null
                              && gpsData.getLatitudeRef() != null
                              && gpsData.getLongitude() != null
                              && gpsData.getLongitudeRef() != null;

        if (!hasRequired) {
            log.debug("GPS data missing required coordinate fields, skipping association for file: {}", fileName);
            return null;
        }

        var optionalExistingGps = gpsLocationRepository.findByLatitudeAndLatitudeRefAndLongitudeAndLongitudeRef(gpsData.getLatitude(), gpsData.getLatitudeRef(),
                gpsData.getLongitude(), gpsData.getLongitudeRef());

        if (optionalExistingGps.isEmpty()) {
            return gpsLocationRepository.save(gpsData);
        }

        var existingGps = optionalExistingGps.get();
        boolean updateExisting = false;
        if (gpsData.getCountry() != null
            && existingGps.getCountry() == null) {
            existingGps.setCountry(gpsData.getCountry());
            updateExisting = true;
        }
        if (gpsData.getCity() != null
            && existingGps.getCity() == null) {
            existingGps.setCity(gpsData.getCity());
            updateExisting = true;
        }
        if (gpsData.getState() != null
            && existingGps.getState() == null) {
            existingGps.setState(gpsData.getState());
            updateExisting = true;
        }
        if (gpsData.getStreet() != null
            && existingGps.getStreet() == null) {
            existingGps.setStreet(gpsData.getStreet());
            updateExisting = true;
        }
        if (gpsData.getSubLocation() != null
            && existingGps.getSubLocation() == null) {
            existingGps.setSubLocation(gpsData.getSubLocation());
            updateExisting = true;
        }

        return updateExisting ? gpsLocationRepository.save(existingGps) : existingGps;
    }

    private void updateTypeSpecificFields(FileEntity existingFile, File file, JSONObject jsonObject, String mimetype) throws IOException {
        switch (existingFile.getFileType()) {
            case ARCHIVE -> {
                var archiveFile = (ArchiveFileEntity) existingFile;
                archiveFile.setCompressionMethod(extractArchiveCompressionMethod(jsonObject));
                archiveFile.setUncompressedSize(extractArchiveUncompressedSize(jsonObject));
                archiveFile.setContentCount(extractArchiveContentCount(jsonObject));
                archiveFile.setIsEncrypted(extractArchiveIsEncrypted(jsonObject));
            }
            case AUDIO -> {
                var audioFile = (AudioFileEntity) existingFile;
                audioFile.setDuration(extractAudioVideoDuration(jsonObject));
                audioFile.setBitRate(extractAudioBitRate(jsonObject, file.length()));
                audioFile.setSampleRate(extractAudioSampleRate(jsonObject));
                audioFile.setCodec(extractAudioCodec(jsonObject));
                audioFile.setChannels(extractAudioChannels(jsonObject));
            }
            case MUSIC -> {
                var musicFile = (MusicFileEntity) existingFile;
                musicFile.setDuration(extractAudioVideoDuration(jsonObject));
                musicFile.setBitRate(extractAudioBitRate(jsonObject, file.length()));
                musicFile.setSampleRate(extractAudioSampleRate(jsonObject));
                musicFile.setCodec(extractAudioCodec(jsonObject));
                musicFile.setChannels(extractAudioChannels(jsonObject));
                musicFile.setArtist(extractMusicArtist(jsonObject));
                musicFile.setAlbumArtist(extractMusicAlbumArtist(jsonObject));
                musicFile.setAlbum(extractMusicAlbum(jsonObject));
                musicFile.setYear(extractMusicYear(jsonObject));
                musicFile.setTrackName(extractMusicTitle(jsonObject));
                musicFile.setTrackNumber(extractMusicTrackNumber(jsonObject));
                musicFile.setTrackTotal(extractMusicTrackTotal(jsonObject));
                musicFile.setGenre(extractMusicGenre(jsonObject));
                musicFile.setDescription(extractMusicDescription(jsonObject));
            }
            case BINARY -> {
                var binary = (BinaryFileEntity) existingFile;
                var label = extractLabel(jsonObject);
                binary.setSoftwareName(label);
                binary.setSoftwareMajorVersion(parseMajorVersionFromText(label != null ? label : file.getName()));
            }
            case DATA -> ((DataFileEntity) existingFile).setDataStructure(determineDataStructure(mimetype));
            case DOCUMENT -> {
                var documentFile = (DocumentFileEntity) existingFile;
                documentFile.setPageCount(extractDocumentPageCount(jsonObject));
                documentFile.setFormat(extractDocumentFormat(jsonObject));
            }
            case EXECUTABLE -> {
                var exe = (ExecutableFileEntity) existingFile;
                exe.setOperatingSystems(determineOperatingSystems(mimetype, file.getName()));
                exe.setScript(isScript(mimetype, file.getName()));
            }
            case FONT -> {
                var fontFile = (FontFileEntity) existingFile;
                fontFile.setFontFamily(extractFontFamily(jsonObject));
                fontFile.setWeight(extractFontWeight(jsonObject));
                fontFile.setStyle(extractFontStyle(jsonObject));
            }
            case ICON -> {
                var iconFile = (IconFileEntity) existingFile;
                var res = extractXYResolution(jsonObject);
                iconFile.setWidth(res.width);
                iconFile.setHeight(res.height);
                iconFile.setIsScalable(extractIconIsScalable(jsonObject));
            }
            case IMAGE -> {
                var imageFile = (ImageFileEntity) existingFile;
                var res = extractImageResolution(jsonObject);
                if (res != null) {
                    imageFile.setWidth(res.width);
                    imageFile.setHeight(res.height);
                }
                imageFile.setColorDepth(extractImageColorDepth(jsonObject));
                imageFile.setDpi(extractImageDpi(jsonObject));
                imageFile.setGroupLabel(extractLabel(jsonObject));
            }
            case INTERACTIVE -> ((InteractiveFileEntity) existingFile).setTechnology(determineInteractiveTechnology(mimetype));
            case VECTOR -> {
                var vectorFile = (VectorFileEntity) existingFile;
                var res = extractXYResolution(jsonObject);
                vectorFile.setWidth(res.width);
                vectorFile.setHeight(res.height);
                vectorFile.setLayersCount(extractVectorLayersCount(jsonObject));
            }
            case VIDEO -> {
                var videoFile = (VideoFileEntity) existingFile;
                var res = extractXYResolution(jsonObject);
                videoFile.setWidth(res.width);
                videoFile.setHeight(res.height);
                videoFile.setFrameRate(extractFrameRate(jsonObject));
                videoFile.setDuration(extractAudioVideoDuration(jsonObject));
                videoFile.setCodec(extractVideoCodec(file));
            }
            default -> {
            }
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected List<Long> processExportDirectory(Path leafDir, StringBuilder errorMessage, ArrayList<String> orphanedFiles,
            ArrayList<ExportFileResponse> successfulFileResponses) {
        return processExportDirectory(leafDir, errorMessage, orphanedFiles, successfulFileResponses, ScanRecorder.NONE);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    protected List<Long> processExportDirectory(Path leafDir, StringBuilder errorMessage, ArrayList<String> orphanedFiles,
            ArrayList<ExportFileResponse> successfulFileResponses, ScanRecorder recorder) {
        var resultList = new ArrayList<Long>(2);
        resultList.add(0L); // scannedFilesCount
        resultList.add(0L); // newFilesCount

        var files = leafDir.toFile()
            .listFiles();

        if (files == null
            || files.length == 0) {
            log.warn("Derivative directory is empty: {}", leafDir);
            return resultList;
        }

        for (var file : files) {
            recorder.checkpoint();
            resultList.set(0, resultList.getFirst() + 1); // Increment scannedFilesCount
            var relativeFilePath = computeRelativeFilePath(exportRootDirectory, file);
            var failed = false;
            // Every outcome of the file (known, orphaned, imported, failed) is one step of the scan
            try {
                // Check first if the file already exists in the database
                var optionalExportFile = exportFileRepository.findByFilePathAndFilename(relativeFilePath, file.getName());
                var sha256sum = computeSha256(file);
                if (sha256sum == null) {
                    failed = true;
                    continue;
                }
                String metadataJson;
                try {
                    metadataJson = exifToolService.readMetadataJson(file);
                } catch (IOException e) {
                    errorMessage.append("Failed to extract metadata from exported file: ")
                        .append(file.getAbsolutePath())
                        .append(" - ")
                        .append(e.getMessage())
                        .append("\n");
                    log.error("Failed to extract metadata from exported file: {}", file.getAbsolutePath(), e);
                    failed = true;
                    throw new RuntimeException(e);
                }

                var metadataObject = metadataJson == null
                                     || metadataJson.isBlank() ? null : metadataToJsonObject(metadataJson);
                if (metadataObject == null) {
                    if (optionalExportFile.isPresent()
                        && sha256sum.equals(optionalExportFile.get()
                            .getSha256sum())) {
                        continue;
                    }
                    log.warn("Metadata could not be parsed for exported file: {}", file.getAbsolutePath());
                    failed = true;
                    continue;
                }

                var originalDocumentId = extractOriginalDocumentId(metadataObject);
                var exportMetadataWriteAttempted = false;
                var originalFileEntity = isBlank(originalDocumentId) ? null : fileRepository.findByOriginalDocumentId(originalDocumentId);
                if (originalFileEntity == null
                    && isBlank(originalDocumentId)
                    && optionalExportFile.isPresent()) {
                    originalFileEntity = optionalExportFile.get()
                        .getFile();
                }
                if (originalFileEntity == null
                    && isBlank(originalDocumentId)) {
                    originalFileEntity = findOriginalByPathAndStem(relativeFilePath, file.getName());
                }

                if (originalFileEntity == null
                    && optionalExportFile.isEmpty()
                    && !isBlank(originalDocumentId)
                    && exportedFilesService.existsByOriginalDocumentId(originalDocumentId)) {
                    log.debug("Export already exists for original document ID {}", originalDocumentId);
                    resultList.set(1, resultList.get(1) + 1);
                    continue;
                }

                if (originalFileEntity == null) {
                    if (optionalExportFile.isPresent()
                        && sha256sum.equals(optionalExportFile.get()
                            .getSha256sum())) {
                        continue;
                    }
                    if (exportedFilesService.existsByPathAndFilename(relativeFilePath, file.getName())) {
                        if (optionalExportFile.isPresent()) {
                            exportFileRepository.delete(optionalExportFile.get());
                        }
                        continue;
                    }
                    log.warn("No original file found for exported file: {}", file.getName());
                    orphanedFiles.add(file.getName());
                    continue;
                }

                if (isSameAsRegisteredOriginal(file, originalFileEntity)) {
                    log.debug("Skipping original file encountered under the export root: {}", file.getAbsolutePath());
                    continue;
                }

                if (optionalExportFile.isEmpty()) {
                    optionalExportFile = exportFileRepository.findByFileId(originalFileEntity.getId());
                }
                var existedBefore = optionalExportFile.isPresent();

                if (originalDocumentIdService != null) {
                    try {
                        originalDocumentIdService.ensureOriginalFileDocumentId(originalFileEntity);
                        originalFileEntity = fileRepository.findById(originalFileEntity.getId())
                            .orElse(originalFileEntity);
                    } catch (IOException e) {
                        log.error("Failed to ensure the original document ID for exported file {}", file.getAbsolutePath(), e);
                        failed = true;
                        continue;
                    }
                }

                var expectedDocumentId = originalFileEntity.getOriginalDocumentId();
                if (isBlank(originalDocumentId)
                    && !isBlank(expectedDocumentId)) {
                    OriginalDocumentIdService.DocumentIdMetadata exportMetadata;
                    try {
                        exportMetadata = ensureDocumentId(file, expectedDocumentId);
                    } catch (IOException e) {
                        log.error("Failed to write the original document ID to exported file {}", file.getAbsolutePath(), e);
                        failed = true;
                        continue;
                    }
                    metadataJson = exportMetadata.metadata();
                    exportMetadataWriteAttempted = true;
                    metadataObject = metadataJson == null
                                     || metadataJson.isBlank() ? null : metadataToJsonObject(metadataJson);
                    originalDocumentId = exportMetadata.documentId();
                    if (metadataObject == null) {
                        log.warn("Metadata could not be parsed after updating exported file: {}", file.getAbsolutePath());
                        failed = true;
                        continue;
                    }
                }

                if (isBlank(originalDocumentId)) {
                    originalDocumentId = expectedDocumentId;
                }

                if (exportMetadataWriteAttempted) {
                    sha256sum = computeSha256(file);
                }
                if (sha256sum == null) {
                    failed = true;
                    continue;
                }

                if (optionalExportFile.isPresent()) {
                    var exportFile = optionalExportFile.get();
                    if (sha256sum.equals(exportFile.getSha256sum())) {
                        var locationChanged = !Objects.equals(exportFile.getFilePath(), relativeFilePath)
                                              || !Objects.equals(exportFile.getFilename(), file.getName());
                        var documentIdChanged = !Objects.equals(exportFile.getOriginalDocumentId(), originalDocumentId);
                        if (locationChanged) {
                            exportFile.setFile(originalFileEntity);
                            exportFile.setFilename(file.getName());
                            exportFile.setFilePath(relativeFilePath);
                            exportFile.setOriginalDocumentId(originalDocumentId);
                            exportFile.setMimetype(extractMimetype(metadataObject));
                            exportFile.setFilesize(file.length());
                            exportFile.setSha256sum(sha256sum);
                            var storedExportFile = exportedFilesService.save(exportFile);
                            successfulFileResponses.add(storedExportFile.toResponse());
                            resultList.set(1, resultList.get(1) + 1);
                        } else if (documentIdChanged) {
                            exportFileRepository.updateDocumentMetadata(exportFile.getId(), sha256sum, file.length(), originalDocumentId);
                        }
                        continue;
                    }
                    log.debug("Export file with same path and name but different content already exists in the database, removing it: {} / {}",
                            relativeFilePath, file.getName());
                    var mimetype = extractMimetype(metadataObject);
                    exportFile.setFile(originalFileEntity);
                    exportFile.setFilename(file.getName());
                    exportFile.setFilePath(relativeFilePath);
                    exportFile.setOriginalDocumentId(originalDocumentId);
                    exportFile.setMimetype(mimetype);
                    exportFile.setFilesize(file.length());
                    exportFile.setSha256sum(sha256sum);
                    var storedExportFile = exportedFilesService.save(exportFile);
                    resultList.set(1, resultList.get(1) + 1);
                    successfulFileResponses.add(storedExportFile.toResponse());
                    continue;
                }

                if (exportedFilesService.existsByPathAndFilename(relativeFilePath, file.getName())) {
                    log.debug("Found already registered exported file at {}: {}", originalDocumentId, file.getName());
                    continue;
                }

                resultList.set(1, resultList.get(1) + 1); // Increment newFilesCount

                // Finally save the exported file entity
                // First get the sha256sum of the exported file
                var mimetype = extractMimetype(metadataObject);

                var exportFileEntity = ExportFileEntity.builder()
                    .file(originalFileEntity)
                    .filename(file.getName())
                    .filePath(relativeFilePath)
                    .originalDocumentId(originalDocumentId)
                    .mimetype(mimetype)
                    .filesize(file.length())
                    .sha256sum(sha256sum)
                    .created(Instant.now())
                    .build();

                // Save the exported file entity onto the database.
                var storedExportFile = exportedFilesService.save(exportFileEntity);
                log.debug("Successfully registered exported file: {}", storedExportFile.getFilename());
                if (!existedBefore) {
                    recorder.exportFileCreated(storedExportFile);
                }
                successfulFileResponses.add(storedExportFile.toResponse());
                // If there is no existing file entity, we may not create a new one
                // So the order is: The FileEntity must always exist in the database before we can process the exported file
            } finally {
                recorder.fileScanned(relativeFilePath + "/" + file.getName(), failed);
            }
        }

        return resultList;
    }

    // Helper to compute relative file path
    private String computeRelativeFilePath(String rootDir, File file) {
        var rootPath = Path.of(rootDir)
            .toAbsolutePath()
            .normalize();
        var filePath = file.toPath()
            .toAbsolutePath()
            .normalize();
        // Remove the filename from the file path
        if (filePath.getFileName() != null) {
            filePath = filePath.getParent();
        }
        var relPath = rootPath.relativize(filePath);
        return "/"
                + relPath.toString()
                    .replace(File.separatorChar, '/');
    }

    private FileEntity findOriginalByPathAndStem(String relativeFilePath, String exportFilename) {
        var exportStem = filenameStem(exportFilename);
        var matches = fileRepository.findByFilePath(relativeFilePath)
            .stream()
            .filter(original -> filenameStem(original.getFilename()).equalsIgnoreCase(exportStem))
            .toList();
        if (matches.size() != 1) {
            log.warn("Expected one original matching exported file {} in {}, found {}", exportFilename, relativeFilePath, matches.size());
            return null;
        }
        return matches.getFirst();
    }

    private String filenameStem(String filename) {
        var dot = filename.lastIndexOf('.');
        return (dot > 0 ? filename.substring(0, dot) : filename).toLowerCase(Locale.ROOT);
    }

    private boolean isSameAsRegisteredOriginal(File exportedFile, FileEntity originalFile) {
        if (originalRootDirectory == null
            || originalFile == null
            || originalFile.getFilename() == null) {
            return false;
        }
        var originalPath = Path.of(originalRootDirectory)
            .resolve(originalFile.getFilePath() == null ? ""
                    : originalFile.getFilePath()
                        .replaceFirst("^/", ""))
            .resolve(originalFile.getFilename());
        try {
            return Files.isSameFile(exportedFile.toPath(), originalPath);
        } catch (IOException e) {
            log.debug("Could not compare original and export paths {} and {}", originalPath, exportedFile, e);
            return false;
        }
    }

    @Transactional
    protected void saveTags(JSONObject jsonObject, FileEntity fileEntity) {
        tagRepository.lockTagMutations();
        var subjects = extractSubjects(jsonObject);

        if (subjects.isEmpty()) {
            return;
        }

        for (var subject : subjects) {
            if (subject == null
                || subject.isBlank()) {
                continue;
            }

            // Find or create tag
            var tag = tagRepository.findByTagName(subject)
                .orElseGet(() -> {
                    TagEntity newTag = TagEntity.builder()
                        .tagName(subject)
                        .tagNameDe(null)
                        .tagNameEn(null)
                        .tagNameEs(null)
                        .tagNameFi(null)
                        .tagNameSv(null)
                        .build();
                    return tagRepository.save(newTag);
                });

            // Check if FileTag already exists
            var exists = fileTagRepository.findByFile(fileEntity)
                .stream()
                .anyMatch(ft -> ft.getTag()
                    .getId()
                    .equals(tag.getId()));
            if (!exists) {
                var fileTag = FileTag.builder()
                    .file(fileEntity)
                    .tag(tag)
                    .build();
                fileTagRepository.save(fileTag);
            }
        }
    }

    @Transactional
    protected void processMetadata(JSONObject jsonObject, FileEntity fileEntity) {
        var metadataEntities = new ArrayList<MetadataEntity>();

        for (String group : jsonObject.keySet()) {
            var groupValue = jsonObject.get(group);

            if (!(groupValue instanceof JSONObject groupObject)) {
                // Skip non-JSONObject entries (e.g., "SourceFile": "/path/to/file")
                continue;
            }
            for (var key : groupObject.keySet()) {
                var value = groupObject.get(key);
                var valueStr = Objects.toString(value, null);
                var entity = MetadataEntity.builder()
                    .file(fileEntity)
                    .metadataGroup(group)
                    .metadataKey(key)
                    .metadataValue(valueStr)
                    .build();
                metadataEntities.add(entity);
            }
        }
        metadataRepository.saveAll(metadataEntities);
    }

    // --- Helpers for new file types ---

    private Integer parseMajorVersionFromText(String text) {
        if (text == null
            || text.isBlank()) {
            return null;
        }
        // Find first number sequence as a major version, optionally followed by dots (e.g. "Name 12.3")
        for (String token : text.split("[^0-9.]")) {
            if (token.isBlank()) {
                continue;
            }
            try {
                // Take the part before first dot as major; a token of only dots (e.g. from "name.bin") splits to nothing
                var parts = token.split("\\.");
                var majorStr = parts.length == 0 ? "" : parts[0];
                if (!majorStr.isBlank()) {
                    return Integer.parseInt(majorStr);
                }
            } catch (NumberFormatException ignored) {
            }
        }
        return null;
    }

    private String determineDataStructure(String mimetype) {
        if (mimetype == null) {
            return "OTHER";
        }
        var mt = mimetype.toLowerCase();
        if (mt.contains("json")) {
            return "JSON";
        }
        if (mt.contains("xml")) {
            return "XML";
        }
        if (mt.contains("ndjson")) {
            return "NDJSON";
        }
        if (mt.contains("yaml")) {
            return "YAML";
        }
        if (mt.contains("csv")) {
            return "CSV";
        }
        if (mt.contains("octet-stream")
            || mt.contains("x-binary")) {
            return "BINARY";
        }
        return "OTHER";
    }

    private String inferMimetypeFromFilename(File file) {
        var filename = file.getName()
            .toLowerCase(Locale.ROOT);
        if (filename.endsWith(".yaml")
            || filename.endsWith(".yml")) {
            return "application/yaml";
        }
        if (filename.endsWith(".msi")) {
            return "application/x-msi";
        }
        return null;
    }

    private Set<String> determineOperatingSystems(String mimetype, String filename) {
        var result = new HashSet<String>();
        var mt = mimetype != null ? mimetype.toLowerCase() : "";
        var name = filename != null ? filename.toLowerCase() : "";

        if (mt.contains("x-ms")
            || name.endsWith(".exe")
            || name.endsWith(".bat")
            || name.endsWith(".msi")
            || name.endsWith(".cmd")) {
            result.add("WINDOWS");
        }
        if (mt.contains("x-executable")
            || name.endsWith(".run")
            || name.endsWith(".bin")) {
            result.add("LINUX");
        }
        if (mt.contains("java-archive")
            || name.endsWith(".jar")) {
            result.add("JVM");
        }
        if (mt.contains("vnd.android.package-archive")
            || name.endsWith(".apk")) {
            result.add("ANDROID");
        }
        if (name.endsWith(".app")
            || mt.contains("mac")
            || mt.contains("x-mach-o")) {
            result.add("MACOS");
        }

        if (result.isEmpty()) {
            result.add("OTHER");
        }
        return result;
    }

    private boolean isScript(String mimetype, String filename) {
        var mt = mimetype != null ? mimetype.toLowerCase() : "";
        var name = filename != null ? filename.toLowerCase() : "";
        return mt.contains("shellscript")
               || mt.contains("x-sh")
               || name.endsWith(".sh")
               || name.endsWith(".bat")
               || name.endsWith(".cmd")
               || name.endsWith(".ps1")
               || name.endsWith(".py")
               || name.endsWith(".pl");
    }

    private String determineInteractiveTechnology(String mimetype) {
        if (mimetype == null) {
            return null;
        }
        var mt = mimetype.toLowerCase();
        if (mt.contains("x-shockwave-flash")) {
            return "FLASH";
        }
        if (mt.contains("x-director")) {
            return "SHOCKWAVE";
        }
        return "OTHER";
    }
}
