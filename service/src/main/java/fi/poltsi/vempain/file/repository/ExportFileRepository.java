package fi.poltsi.vempain.file.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import fi.poltsi.vempain.file.entity.ExportFileEntity;

@Repository
public interface ExportFileRepository extends JpaRepository<ExportFileEntity, Long> {

    ExportFileEntity findByOriginalDocumentId(String originalDocumentId);

    Optional<ExportFileEntity> findByFilePathAndFilename(String path, String filename);

    Optional<ExportFileEntity> findByFileId(Long fileId);

    @Modifying
    @Transactional
    @Query("""
            UPDATE ExportFileEntity e
            SET e.sha256sum = :sha256sum,
                e.filesize = :filesize,
                e.originalDocumentId = :originalDocumentId
            WHERE e.id = :id
            """)
    int updateDocumentMetadata(@Param("id") long id, @Param("sha256sum") String sha256sum, @Param("filesize") long filesize,
            @Param("originalDocumentId") String originalDocumentId);

    @Query(value = """
            SELECT e.*
            FROM export_files e
            WHERE (e.mimetype LIKE 'image/%' OR e.mimetype LIKE 'video/%')
              AND NOT EXISTS (
                  SELECT 1
                  FROM file_thumbnails t
                  WHERE t.file_id = e.file_id
              )
            ORDER BY RANDOM()
            """, nativeQuery = true)
    List<ExportFileEntity> findImagesMissingThumbnails(Pageable pageable);

    /**
     * Size of the backlog {@link #findImagesMissingThumbnails} works through, for the metrics gauge.
     */
    @Query(value = """
            SELECT COUNT(*)
            FROM export_files e
            WHERE (e.mimetype LIKE 'image/%' OR e.mimetype LIKE 'video/%')
              AND NOT EXISTS (
                  SELECT 1
                  FROM file_thumbnails t
                  WHERE t.file_id = e.file_id
              )
            """, nativeQuery = true)
    long countImagesMissingThumbnails();
}
