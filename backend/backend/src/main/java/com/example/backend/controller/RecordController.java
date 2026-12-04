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

    @GetMapping
    public Dtos.SearchResult list(@PathVariable Long datasetId,
                                  @RequestParam(defaultValue = "") String q,
                                  @RequestParam(required = false) String column,
                                  @RequestParam(required = false) String sort,
                                  @RequestParam(defaultValue = "asc") String dir,
                                  @RequestParam(defaultValue = "0") int page,
                                  @RequestParam(defaultValue = "25") int size) {
        currentUser.getOwnedDataset(datasetId);

        String term = q.trim();
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);

        String searchPath = null;
        if (!term.isEmpty() && column != null && !column.isBlank()) {
            searchPath = jsonPath(column);
        }

        String sortPath = null;
        FieldType sortType = FieldType.TEXT;
        if (sort != null && !sort.isBlank()) {
            for (DatasetColumn c : columns.findByDatasetIdOrderBySortOrder(datasetId)) {
                if (c.getName().equals(sort)) {
                    sortPath = jsonPath(sort);
                    sortType = c.getDataType();
                    break;
                }
            }
        }

        RecordQueryService.Page result = query.find(datasetId, term, searchPath, sortPath,
                sortType, "desc".equalsIgnoreCase(dir), safePage, safeSize);
        return new Dtos.SearchResult(result.total(),
                result.records().stream().map(RecordController::toDto).toList());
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
