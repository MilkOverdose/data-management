package com.example.backend.service;

import com.example.backend.dto.SummaryDtos.*;
import com.example.backend.model.DataRecord;
import com.example.backend.model.DatasetColumn;
import com.example.backend.model.FieldType;
import com.example.backend.repository.DataRecordRepository;
import com.example.backend.repository.DatasetColumnRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Builds a per-column statistical summary of a dataset. Records are read in id-ordered
 * batches so a large dataset is never loaded into memory in one go.
 */
@Service
public class SummaryService {

    static final int BATCH = 1000;
    static final int TOP_N = 5;
    static final int BINS = 10;
    /** Stop tracking new distinct values past this point, to bound memory on huge text columns. */
    static final int MAX_TRACKED_DISTINCT = 10_000;

    private final DataRecordRepository records;
    private final DatasetColumnRepository columns;

    public SummaryService(DataRecordRepository records, DatasetColumnRepository columns) {
        this.records = records;
        this.columns = columns;
    }

    public DatasetSummary summarize(Long datasetId) {
        List<DatasetColumn> cols = columns.findByDatasetIdOrderBySortOrder(datasetId);
        Accumulator acc = new Accumulator(cols);
        long after = 0;
        while (true) {
            List<DataRecord> batch = records.findBatchAfter(datasetId, after, BATCH);
            if (batch.isEmpty()) {
                break;
            }
            for (DataRecord r : batch) {
                acc.add(r.getData());
                after = r.getId();
            }
            if (batch.size() < BATCH) {
                break;
            }
        }
        return acc.finish();
    }

    /** Pure computation over rows; exposed for tests. */
    public static DatasetSummary summarize(List<DatasetColumn> cols, Iterable<Map<String, Object>> rows) {
        Accumulator acc = new Accumulator(cols);
        for (Map<String, Object> row : rows) {
            acc.add(row);
        }
        return acc.finish();
    }

    // ---------------------------------------------------------------------------------------

    private static final class Accumulator {
        private final List<ColumnAcc> accs = new ArrayList<>();
        private long rows;

        Accumulator(List<DatasetColumn> cols) {
            for (DatasetColumn c : cols) {
                accs.add(new ColumnAcc(c.getName(), c.getDataType()));
            }
        }

        void add(Map<String, Object> row) {
            rows++;
            for (ColumnAcc a : accs) {
                a.add(row == null ? null : row.get(a.name));
            }
        }

        DatasetSummary finish() {
            List<ColumnSummary> out = new ArrayList<>();
            long filledCells = 0;
            for (ColumnAcc a : accs) {
                out.add(a.finish(rows));
                filledCells += a.filled;
            }
            long total = rows * accs.size();
            double completeness = total == 0 ? 0 : (double) filledCells / total;
            return new DatasetSummary(rows, accs.size(), filledCells, total, completeness, out);
        }
    }

    private static final class ColumnAcc {
        final String name;
        final FieldType type;
        long filled;
        long missing;
        long invalid;

        final Map<String, Long> freq = new HashMap<>();
        boolean capped;

        // numbers
        double[] nums = new double[64];
        int numCount;
        double sum;
        double mean;
        double m2;

        // dates
        LocalDate minDate;
        LocalDate maxDate;

        // booleans
        long trues;
        long falses;

        // text
        int minLen = Integer.MAX_VALUE;
        int maxLen;
        long totalLen;

        ColumnAcc(String name, FieldType type) {
            this.name = name;
            this.type = type == null ? FieldType.TEXT : type;
        }

        void add(Object raw) {
            if (raw == null || (raw instanceof String s && s.isBlank())) {
                missing++;
                return;
            }
            filled++;
            String text = raw.toString();
            track(text);

            switch (type) {
                case NUMBER -> {
                    if (raw instanceof Number n && Double.isFinite(n.doubleValue())) {
                        addNumber(n.doubleValue());
                    } else {
                        invalid++;
                    }
                }
                case DATE -> {
                    LocalDate d = parseDate(text);
                    if (d == null) {
                        invalid++;
                    } else {
                        if (minDate == null || d.isBefore(minDate)) minDate = d;
                        if (maxDate == null || d.isAfter(maxDate)) maxDate = d;
                    }
                }
                case BOOLEAN -> {
                    if (raw instanceof Boolean b) {
                        if (b) trues++; else falses++;
                    } else {
                        invalid++;
                    }
                }
                default -> {
                    int len = text.length();
                    minLen = Math.min(minLen, len);
                    maxLen = Math.max(maxLen, len);
                    totalLen += len;
                }
            }
        }

        private void track(String text) {
            Long c = freq.get(text);
            if (c != null) {
                freq.put(text, c + 1);
            } else if (freq.size() < MAX_TRACKED_DISTINCT) {
                freq.put(text, 1L);
            } else {
                capped = true;
            }
        }

        private void addNumber(double v) {
            if (numCount == nums.length) {
                nums = Arrays.copyOf(nums, nums.length * 2);
            }
            nums[numCount++] = v;
            sum += v;
            double delta = v - mean;          // Welford's running mean/variance
            mean += delta / numCount;
            m2 += delta * (v - mean);
        }

        private static LocalDate parseDate(String s) {
            try {
                return LocalDate.parse(s.length() >= 10 ? s.substring(0, 10) : s);
            } catch (DateTimeParseException e) {
                return null;
            }
        }

        ColumnSummary finish(long rows) {
            List<TopValue> top = freq.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                            .thenComparing(Map.Entry.comparingByKey()))
                    .limit(TOP_N)
                    .map(e -> new TopValue(e.getKey(), e.getValue()))
                    .toList();

            NumberStats number = null;
            DateStats date = null;
            BooleanStats bool = null;
            TextStats text = null;

            switch (type) {
                case NUMBER -> number = numberStats();
                case DATE -> {
                    if (minDate != null) {
                        date = new DateStats(minDate.toString(), maxDate.toString(),
                                ChronoUnit.DAYS.between(minDate, maxDate));
                    }
                }
                case BOOLEAN -> bool = new BooleanStats(trues, falses);
                default -> {
                    long strings = filled;
                    if (strings > 0) {
                        text = new TextStats(minLen, maxLen, (double) totalLen / strings);
                    }
                }
            }
            double ratio = rows == 0 ? 0 : (double) filled / rows;
            return new ColumnSummary(name, type, filled, missing, ratio, invalid,
                    freq.size(), capped, top, number, date, bool, text);
        }

        private NumberStats numberStats() {
            if (numCount == 0) {
                return null;
            }
            double[] v = Arrays.copyOf(nums, numCount);
            Arrays.sort(v);
            double min = v[0];
            double max = v[numCount - 1];
            double median = numCount % 2 == 1
                    ? v[numCount / 2]
                    : (v[numCount / 2 - 1] + v[numCount / 2]) / 2.0;
            double std = numCount > 1 ? Math.sqrt(m2 / (numCount - 1)) : 0;
            return new NumberStats(min, max, mean, median, sum, std, histogram(v, min, max));
        }

        private static List<Bin> histogram(double[] sorted, double min, double max) {
            if (min == max) {
                return List.of(new Bin(min, max, sorted.length));
            }
            long[] counts = new long[BINS];
            double width = (max - min) / BINS;
            for (double d : sorted) {
                int i = (int) ((d - min) / width);
                counts[Math.min(i, BINS - 1)]++;
            }
            List<Bin> bins = new ArrayList<>();
            for (int i = 0; i < BINS; i++) {
                bins.add(new Bin(min + i * width, i == BINS - 1 ? max : min + (i + 1) * width, counts[i]));
            }
            return bins;
        }
    }
}
