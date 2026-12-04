package com.example.backend.dto;

import com.example.backend.model.FieldType;

import java.time.LocalDateTime;
import java.util.List;

public final class ImportDtos {

    private ImportDtos() {}

    public record PreviewColumn(int index, String header, FieldType detectedType) {}

    public record PreviewResponse(String fileName, List<String> sheets, String sheet,
                                  int totalRows, List<PreviewColumn> columns,
                                  List<List<String>> sampleRows) {}

    public record ColumnMapping(int index, String name, FieldType type, boolean skip) {}

    public record ImportSummary(Long datasetId, String datasetName, int imported,
                                int skipped, int failed, List<String> issues) {}

    public record ImportJobDto(Long id, String fileName, String sheetName, String datasetName,
                               int imported, int skipped, int failed, LocalDateTime createdAt) {}
}