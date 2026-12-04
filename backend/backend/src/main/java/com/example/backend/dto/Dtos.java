package com.example.backend.dto;

import com.example.backend.model.FieldType;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class Dtos {

    private Dtos() {}

    public record DatasetDto(Long id, String name, long recordCount, LocalDateTime createdAt) {}

    public record ColumnDto(Long id, String name, FieldType dataType, int sortOrder) {}

    public record NameRequest(String name) {}

    public record ColumnRequest(String name, FieldType dataType) {}

    public record RecordRequest(Map<String, Object> data) {}

    public record SearchResult(long total, List<RecordDto> records) {}
}