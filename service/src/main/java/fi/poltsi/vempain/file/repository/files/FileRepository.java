package fi.poltsi.vempain.file.repository.files;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import fi.poltsi.vempain.file.entity.FileEntity;

@Repository
public interface FileRepository extends JpaRepository<FileEntity, Long>, JpaSpecificationExecutor<FileEntity> {

    Optional<FileEntity> findByFilePathAndFilename(String filePath, String filename);

    List<FileEntity> findByFilePath(String filePath);

    /**
     * Files whose ACL link is unusable: either no acl_id has been assigned (0 or negative) or the acl table has no rows for the id. Such files are denied for
     * everyone until {@code FileAclRepairSchedule} re-creates an ACL for the creator.
     */
    @Query("SELECT f FROM FileEntity f WHERE f.aclId <= 0 OR NOT EXISTS (SELECT a.id FROM Acl a WHERE a.aclId = f.aclId)")
    List<FileEntity> findFilesWithoutAcl();

    FileEntity findByOriginalDocumentId(String originalDocumentId);

    @Query("SELECT f.id FROM FileEntity f ORDER BY f.id")
    List<Long> findAllIds();

    @Modifying
    @Transactional
    @Query("""
            UPDATE FileEntity f
            SET f.sha256sum = :sha256sum,
                f.filesize = :filesize,
                f.originalDocumentId = :originalDocumentId,
                f.metadataRaw = :metadataRaw
            WHERE f.id = :id
            """)
    int updateDocumentMetadata(@Param("id") long id, @Param("sha256sum") String sha256sum, @Param("filesize") long filesize,
            @Param("originalDocumentId") String originalDocumentId, @Param("metadataRaw") String metadataRaw);

    @Query("""
            SELECT f
            FROM FileEntity f
            WHERE f.fileType = fi.poltsi.vempain.common.api.FileTypeEnum.VIDEO
              AND NOT EXISTS (SELECT e.id FROM ExportFileEntity e WHERE e.file = f)
              AND NOT EXISTS (SELECT q.id FROM FileProcessingQueueEntity q WHERE q.file = f)
            ORDER BY f.id
            """)
    List<FileEntity> findVideosMissingExports(Pageable pageable);

    @Query(value = "SELECT file_type AS fileType, COUNT(*) AS fileCount FROM files GROUP BY file_type", nativeQuery = true)
    List<FileTypeCountProjection> countFilesByType();

    @Query(value = """
            SELECT file_type AS fileType, EXTRACT(YEAR FROM original_datetime)::int AS creationYear, COUNT(*) AS fileCount
            FROM files
            WHERE original_datetime IS NOT NULL
            GROUP BY file_type, EXTRACT(YEAR FROM original_datetime)
            """, nativeQuery = true)
    List<FileTypeYearCountProjection> countFilesByTypeAndCreationYear();

    @Query(value = "SELECT COUNT(DISTINCT gps_location_id) FROM files WHERE gps_location_id IS NOT NULL", nativeQuery = true)
    long countFilesWithGpsLocations();

    @Query(value = "SELECT COUNT(DISTINCT file_id) FROM file_tags", nativeQuery = true)
    long countFilesWithTags();

    @Query(value = "SELECT COUNT(*) FROM files", nativeQuery = true)
    long countTotalFiles();

    @Query(value = "SELECT COALESCE(SUM(filesize), 0) FROM files", nativeQuery = true)
    long sumFileSizes();

    @Query(value = "SELECT COALESCE(MAX(filesize), 0) FROM files", nativeQuery = true)
    long maxFileSize();

    @Query(value = "SELECT COALESCE(AVG(filesize), 0) FROM files", nativeQuery = true)
    BigDecimal averageFileSize();

    @Query(value = """
            SELECT file_type AS fileType, MAX(filesize) AS largestFileSize, AVG(filesize) AS averageFileSize
            FROM files
            GROUP BY file_type
            """, nativeQuery = true)
    List<FileTypeSizeProjection> summarizeFileSizesByType();

    @Query(value = "SELECT COUNT(fgf.file_id) FROM file_group fg LEFT JOIN file_group_files fgf ON fgf.file_group_id = fg.id GROUP BY fg.id",
            nativeQuery = true)
    List<Long> findFileGroupSizes();
}
