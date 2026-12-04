package com.example.backend.model;

import jakarta.persistence.*;

@Entity
@Table(name = "dataset_column")
public class DatasetColumn {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dataset_id")
    private Dataset dataset;

    private String name;

    @Enumerated(EnumType.STRING)
    private FieldType dataType = FieldType.TEXT;

    private int sortOrder;

    public DatasetColumn() {}

    public DatasetColumn(Dataset dataset, String name, FieldType dataType, int sortOrder) {
        this.dataset = dataset;
        this.name = name;
        this.dataType = dataType;
        this.sortOrder = sortOrder;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Dataset getDataset() { return dataset; }
    public void setDataset(Dataset dataset) { this.dataset = dataset; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public FieldType getDataType() { return dataType; }
    public void setDataType(FieldType dataType) { this.dataType = dataType; }
    public int getSortOrder() { return sortOrder; }
    public void setSortOrder(int sortOrder) { this.sortOrder = sortOrder; }
}