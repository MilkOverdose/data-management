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

    /** One filter line: op is contains, equals, starts_with, range, is, empty or not_empty. */
    public record FilterSpec(String column, String op, String value, String value2) {}

    /** Everything the table can ask for in one request. */
    public record RecordQuery(String q, String column, String sort, String dir,
                              Integer page, Integer size, List<FilterSpec> filters) {}
}