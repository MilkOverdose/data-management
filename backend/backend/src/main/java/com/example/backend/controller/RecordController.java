package com.example.backend.controller;

import com.example.backend.dto.Dtos;
import com.example.backend.dto.RecordDto;
import com.example.backend.model.DataRecord;
import com.example.backend.model.Dataset;
import com.example.backend.model.DatasetColumn;
import com.example.backend.model.FieldType;
import com.example.backend.repository.DataRecordRepository;
import com.example.backend.repository.DatasetColumnRepository;
import com.example.backend.security.CurrentUserService;
import com.example.backend.service.RecordQueryService;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/datasets/{datasetId}/records")
public class RecordController {

    private final DataRecordRepository repo;
    private final DatasetColumnRepository columns;
    private final RecordQueryService query;
    private final CurrentUserService currentUser;

    public RecordController(DataRecordRepository repo,
                            DatasetColumnRepository columns,
                            RecordQueryService query,
                            CurrentUserService currentUser) {
        this.repo = repo;
        this.columns = columns;
        this.query = query;
        this.currentUser = currentUser;
    }

    private static final int MAX_FILTERS = 20;

    @PostMapping("/search")
    public Dtos.SearchResult search(@PathVariable Long datasetId, @RequestBody Dtos.RecordQuery req) {
        currentUser.getOwnedDataset(datasetId);

        String term = req.q() == null ? "" : req.q().trim();
        int size = Math.min(Math.max(req.size() == null ? 25 : req.size(), 1), 100);
        int page = Math.max(req.page() == null ? 0 : req.page(), 0);

        Map<String, DatasetColumn> byName = new LinkedHashMap<>();
        for (DatasetColumn c : columns.findByDatasetIdOrderBySortOrder(datasetId)) {
            byName.put(c.getName(), c);
        }

        String searchPath = null;
        if (!term.isEmpty() && req.column() != null && !req.column().isBlank()) {
            searchPath = jsonPath(req.column());
        }

        String sortPath = null;
        FieldType sortType = FieldType.TEXT;
        DatasetColumn sortColumn = req.sort() == null ? null : byName.get(req.sort());
        if (sortColumn != null) {
            sortPath = jsonPath(sortColumn.getName());
            sortType = sortColumn.getDataType();
        }

        RecordQueryService.Page result = query.find(datasetId, term, searchPath,
                toFilters(byName, req.filters()), sortPath, sortType,
                "desc".equalsIgnoreCase(req.dir()), page, size);
        return new Dtos.SearchResult(result.total(),
                result.records().stream().map(RecordController::toDto).toList());
    }

    /** Checks every filter against the dataset's real columns and types. Blank filters are ignored. */
    private static List<RecordQueryService.Filter> toFilters(Map<String, DatasetColumn> byName,
                                                             List<Dtos.FilterSpec> specs) {
        List<RecordQueryService.Filter> out = new ArrayList<>();
        if (specs == null) {
            return out;
        }
        if (specs.size() > MAX_FILTERS) {
            throw badRequest("Too many filters (maximum " + MAX_FILTERS + ")");
        }
        for (Dtos.FilterSpec s : specs) {
            if (s == null) {
                continue;
            }
            DatasetColumn col = s.column() == null ? null : byName.get(s.column());
            if (col == null) {
                throw badRequest("Unknown column in filter: " + s.column());
            }
            String op = s.op() == null ? "" : s.op();
            String v = s.value() == null ? "" : s.value().trim();
            String v2 = s.value2() == null ? "" : s.value2().trim();
            String path = jsonPath(col.getName());

            if (op.equals("empty")) {
                out.add(new RecordQueryService.Filter(path, RecordQueryService.Kind.EMPTY, null, null));
                continue;
            }
            if (op.equals("not_empty")) {
                out.add(new RecordQueryService.Filter(path, RecordQueryService.Kind.NOT_EMPTY, null, null));
                continue;
            }

            switch (col.getDataType()) {
                case TEXT -> {
                    RecordQueryService.Kind kind = switch (op) {
                        case "contains" -> RecordQueryService.Kind.CONTAINS;
                        case "equals" -> RecordQueryService.Kind.EQUALS;
                        case "starts_with" -> RecordQueryService.Kind.STARTS_WITH;
                        default -> throw wrongOp(op, col);
                    };
                    if (!v.isEmpty()) {
                        out.add(new RecordQueryService.Filter(path, kind, v, null));
                    }
                }
                case NUMBER -> {
                    if (!op.equals("range")) {
                        throw wrongOp(op, col);
                    }
                    if (!v.isEmpty() || !v2.isEmpty()) {
                        out.add(new RecordQueryService.Filter(path, RecordQueryService.Kind.NUMBER_RANGE,
                                parseDecimal(v, col), parseDecimal(v2, col)));
                    }
                }
                case DATE -> {
                    if (!op.equals("range")) {
                        throw wrongOp(op, col);
                    }
                    if (!v.isEmpty() || !v2.isEmpty()) {
                        out.add(new RecordQueryService.Filter(path, RecordQueryService.Kind.DATE_RANGE,
                                parseDate(v), parseDate(v2)));
                    }
                }
                case BOOLEAN -> {
                    if (!op.equals("is")) {
                        throw wrongOp(op, col);
                    }
                    if (!v.isEmpty()) {
                        if (!v.equalsIgnoreCase("true") && !v.equalsIgnoreCase("false")) {
                            throw badRequest("Choose true or false for column \"" + col.getName() + "\"");
                        }
                        out.add(new RecordQueryService.Filter(path, RecordQueryService.Kind.BOOLEAN,
                                v.equalsIgnoreCase("true"), null));
                    }
                }
            }
        }
        return out;
    }

    private static BigDecimal parseDecimal(String v, DatasetColumn col) {
        if (v.isEmpty()) {
            return null;
        }
        if (!v.matches("-?\\d{1,20}(\\.\\d{1,20})?")) {
            throw badRequest("\"" + v + "\" is not a valid number for column \"" + col.getName() + "\"");
        }
        return new BigDecimal(v);
    }

    private static String parseDate(String v) {
        if (v.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(v).toString();
        } catch (DateTimeException e) {
            throw badRequest("Dates must look like 2024-03-01");
        }
    }

    private static ResponseStatusException wrongOp(String op, DatasetColumn col) {
        return badRequest("\"" + op + "\" cannot be used on the " + col.getDataType().name().toLowerCase()
                + " column \"" + col.getName() + "\"");
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    @PostMapping
    public RecordDto create(@PathVariable Long datasetId, @RequestBody Dtos.RecordRequest req) {
        Dataset dataset = currentUser.getOwnedDataset(datasetId);
        DataRecord record = new DataRecord(dataset, cleanData(datasetId, req.data()));
        return toDto(repo.save(record));
    }

    @PutMapping("/{id}")
    @Transactional
    public RecordDto update(@PathVariable Long datasetId,
                            @PathVariable Long id,
                            @RequestBody Dtos.RecordRequest req) {
        currentUser.getOwnedDataset(datasetId);

        DataRecord record = repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found"));
        if (!record.getDataset().getId().equals(datasetId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Record not found");
        }
        record.setData(cleanData(datasetId, req.data()));
        return toDto(repo.save(record));
    }

    @DeleteMapping
    @Transactional
    public void deleteMany(@PathVariable Long datasetId, @RequestParam List<Long> ids) {
        currentUser.getOwnedDataset(datasetId);
        repo.deleteByIdInAndDatasetId(ids, datasetId);
    }

    private static String jsonPath(String name) {
        return "$.\"" + name.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    /** Keeps only the dataset's columns, in order, and converts values to the column's type. */
    private Map<String, Object> cleanData(Long datasetId, Map<String, Object> input) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (DatasetColumn c : columns.findByDatasetIdOrderBySortOrder(datasetId)) {
            Object raw = input == null ? null : input.get(c.getName());
            out.put(c.getName(), coerce(c.getDataType(), raw));
        }
        return out;
    }

    private static Object coerce(FieldType type, Object value) {
        if (value == null) {
            return null;
        }
        String s = value.toString().trim();
        if (s.isEmpty()) {
            return null;
        }
        return switch (type) {
            case NUMBER -> parseNumber(s);
            case BOOLEAN -> parseBoolean(s);
            default -> s;
        };
    }

    private static Object parseNumber(String s) {
        try {
            return Long.parseLong(s);
        } catch (NumberFormatException ignored) {
        }
        try {
            double d = Double.parseDouble(s);
            if (!Double.isNaN(d) && !Double.isInfinite(d)) {
                return d;
            }
        } catch (NumberFormatException ignored) {
        }
        return s;
    }

    private static Object parseBoolean(String s) {
        if (s.equalsIgnoreCase("true") || s.equalsIgnoreCase("yes") || s.equals("1")) {
            return Boolean.TRUE;
        }
        if (s.equalsIgnoreCase("false") || s.equalsIgnoreCase("no") || s.equals("0")) {
            return Boolean.FALSE;
        }
        return s;
    }

    private static RecordDto toDto(DataRecord r) {
        return new RecordDto(r.getId(), r.getData());
    }
}
