package com.example.backend.repository;

import com.example.backend.model.DataRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;

public interface DataRecordRepository extends JpaRepository<DataRecord, Long> {

    long countByDatasetId(Long datasetId);

    void deleteByDatasetId(Long datasetId);

    void deleteByIdInAndDatasetId(Collection<Long> ids, Long datasetId);

    @Query(value = "SELECT * FROM data_record WHERE dataset_id = :did ORDER BY id", nativeQuery = true)
    List<DataRecord> findAllInDataset(@Param("did") Long did);

    /** Keyset paging: the next batch of records with id greater than {@code after}. */
    @Query(value = "SELECT * FROM data_record WHERE dataset_id = :did AND id > :after ORDER BY id LIMIT :lim", nativeQuery = true)
    List<DataRecord> findBatchAfter(@Param("did") Long did, @Param("after") long after, @Param("lim") int lim);

    @Query(value = "SELECT * FROM data_record WHERE dataset_id = :did ORDER BY id LIMIT 500", nativeQuery = true)
    List<DataRecord> findFirstPage(@Param("did") Long did);

    @Query(value = """
            SELECT * FROM data_record
            WHERE dataset_id = :did
            AND CAST(JSON_EXTRACT(data, '$.*') AS CHAR) LIKE CONCAT('%', :term, '%')
            ORDER BY id LIMIT 500
            """, nativeQuery = true)
    List<DataRecord> search(@Param("did") Long did, @Param("term") String term);

    @Query(value = """
            SELECT COUNT(*) FROM data_record
            WHERE dataset_id = :did
            AND CAST(JSON_EXTRACT(data, '$.*') AS CHAR) LIKE CONCAT('%', :term, '%')
            """, nativeQuery = true)
    long countSearch(@Param("did") Long did, @Param("term") String term);

    @Query(value = """
            SELECT * FROM data_record
            WHERE dataset_id = :did
            AND JSON_UNQUOTE(JSON_EXTRACT(data, :path)) LIKE CONCAT('%', :term, '%')
            ORDER BY id LIMIT 500
            """, nativeQuery = true)
    List<DataRecord> searchColumn(@Param("did") Long did,
                                  @Param("path") String path,
                                  @Param("term") String term);

    @Query(value = """
            SELECT COUNT(*) FROM data_record
            WHERE dataset_id = :did
            AND JSON_UNQUOTE(JSON_EXTRACT(data, :path)) LIKE CONCAT('%', :term, '%')
            """, nativeQuery = true)
    long countSearchColumn(@Param("did") Long did,
                           @Param("path") String path,
                           @Param("term") String term);
}