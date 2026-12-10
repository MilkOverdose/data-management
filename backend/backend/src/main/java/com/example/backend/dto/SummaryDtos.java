package com.example.backend.dto;

import com.example.backend.model.FieldType;

import java.util.List;

/** Response shapes for the dataset summary. Ratios are fractions between 0 and 1. */
public final class SummaryDtos {

    private SummaryDtos() {}

    public record DatasetSummary(long recordCount, int columnCount, long filledCells, long totalCells,
                                 double completeness, List<ColumnSummary> columns) {}

    public record ColumnSummary(String name, FieldType dataType,
                                long filled, long missing, double filledRatio,
                                long invalid,
                                long distinct, boolean distinctCapped,
                                List<TopValue> topValues,
                                NumberStats number, DateStats date,
                                BooleanStats bool, TextStats text) {}

    public record TopValue(String value, long count) {}

    public record NumberStats(double min, double max, double mean, double median,
                              double sum, double stdDev, List<Bin> histogram) {}

    public record Bin(double from, double to, long count) {}

    public record DateStats(String min, String max, long spanDays) {}

    public record BooleanStats(long trueCount, long falseCount) {}

    public record TextStats(int minLength, int maxLength, double avgLength) {}
}
