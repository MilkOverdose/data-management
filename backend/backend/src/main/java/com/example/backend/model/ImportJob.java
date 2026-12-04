package com.example.backend.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class ImportJob {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String fileName;
    private String sheetName;
    private Long datasetId;
    private String datasetName;
    private int imported;
    private int skipped;
    private int failed;
    private LocalDateTime createdAt = LocalDateTime.now();

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User owner;

    public ImportJob() {}

    public ImportJob(String fileName, String sheetName, Long datasetId, String datasetName,
                     int imported, int skipped, int failed) {
        this.fileName = fileName;
        this.sheetName = sheetName;
        this.datasetId = datasetId;
        this.datasetName = datasetName;
        this.imported = imported;
        this.skipped = skipped;
        this.failed = failed;
    }

    public Long getId() { return id; }
    public String getFileName() { return fileName; }
    public String getSheetName() { return sheetName; }
    public Long getDatasetId() { return datasetId; }
    public String getDatasetName() { return datasetName; }
    public int getImported() { return imported; }
    public int getSkipped() { return skipped; }
    public int getFailed() { return failed; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }
}
