package com.example.backend.repository;

import com.example.backend.model.Dataset;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DatasetRepository extends JpaRepository<Dataset, Long> {
    List<Dataset> findAllByOwnerId(Long ownerId);
    Optional<Dataset> findByIdAndOwnerId(Long id, Long ownerId);
}
