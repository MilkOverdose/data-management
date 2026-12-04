package com.example.backend.repository;

import com.example.backend.model.DatasetColumn;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DatasetColumnRepository extends JpaRepository<DatasetColumn, Long> {

    List<DatasetColumn> findByDatasetIdOrderBySortOrder(Long datasetId);

    boolean existsByDatasetIdAndNameIgnoreCase(Long datasetId, String name);

    void deleteByDatasetId(Long datasetId);
}