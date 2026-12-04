package com.example.backend.repository;

import com.example.backend.model.ImportJob;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ImportJobRepository extends JpaRepository<ImportJob, Long> {
    List<ImportJob> findTop50ByOwnerIdOrderByIdDesc(Long ownerId);
}
