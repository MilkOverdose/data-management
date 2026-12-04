package com.example.backend.controller;

import com.example.backend.dto.Dtos;
import com.example.backend.model.DataRecord;
import com.example.backend.model.Dataset;
import com.example.backend.model.DatasetColumn;
import com.example.backend.model.FieldType;
import com.example.backend.repository.DataRecordRepository;
import com.example.backend.repository.DatasetColumnRepository;
import com.example.backend.security.CurrentUserService;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class ColumnController {

    private final DatasetColumnRepository columns;
    private final DataRecordRepository records;
    private final CurrentUserService currentUser;

    public ColumnController(DatasetColumnRepository columns,
                            DataRecordRepository records,
                            CurrentUserService currentUser) {
        this.columns = columns;
        this.records = records;
        this.currentUser = currentUser;
    }

    @GetMapping("/datasets/{datasetId}/columns")
    public List<Dtos.ColumnDto> list(@PathVariable Long datasetId) {
        currentUser.getOwnedDataset(datasetId);
        return columns.findByDatasetIdOrderBySortOrder(datasetId).stream()
                .map(ColumnController::toDto).toList();
    }

    @PostMapping("/datasets/{datasetId}/columns")
    public Dtos.ColumnDto create(@PathVariable Long datasetId,
                                 @RequestBody Dtos.ColumnRequest req) {
        Dataset dataset = currentUser.getOwnedDataset(datasetId);
        String name = clean(req.name());
        if (columns.existsByDatasetIdAndNameIgnoreCase(datasetId, name)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A column named \"" + name + "\" already exists");
        }
        int next = columns.findByDatasetIdOrderBySortOrder(datasetId).size();
        FieldType type = req.dataType() == null ? FieldType.TEXT : req.dataType();
        return toDto(columns.save(new DatasetColumn(dataset, name, type, next)));
    }

    @PutMapping("/columns/{id}")
    @Transactional
    public Dtos.ColumnDto update(@PathVariable Long id, @RequestBody Dtos.ColumnRequest req) {
        DatasetColumn column = columns.findById(id).orElseThrow(ColumnController::notFound);
        Long datasetId = column.getDataset().getId();
        currentUser.getOwnedDataset(datasetId);

        String oldName = column.getName();
        String newName = clean(req.name());

        if (!newName.equalsIgnoreCase(oldName)
                && columns.existsByDatasetIdAndNameIgnoreCase(datasetId, newName)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "A column named \"" + newName + "\" already exists");
        }
        if (!newName.equals(oldName)) {
            rewriteKeys(datasetId, oldName, newName);
            column.setName(newName);
        }
        if (req.dataType() != null) {
            column.setDataType(req.dataType());
        }
        return toDto(columns.save(column));
    }

    @DeleteMapping("/columns/{id}")
    @Transactional
    public void delete(@PathVariable Long id) {
        DatasetColumn column = columns.findById(id).orElseThrow(ColumnController::notFound);
        Long datasetId = column.getDataset().getId();
        currentUser.getOwnedDataset(datasetId);

        rewriteKeys(datasetId, column.getName(), null);
        columns.delete(column);
    }

    /** Renames a key in every record of the dataset, or removes it when newName is null. */
    private void rewriteKeys(Long datasetId, String oldName, String newName) {
        List<DataRecord> all = records.findAllInDataset(datasetId);
        for (DataRecord r : all) {
            Map<String, Object> updated = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : r.getData().entrySet()) {
                if (e.getKey().equals(oldName)) {
                    if (newName != null) {
                        updated.put(newName, e.getValue());
                    }
                } else {
                    updated.put(e.getKey(), e.getValue());
                }
            }
            r.setData(updated);
        }
        records.saveAll(all);
    }

    private static Dtos.ColumnDto toDto(DatasetColumn c) {
        return new Dtos.ColumnDto(c.getId(), c.getName(), c.getDataType(), c.getSortOrder());
    }

    private static String clean(String name) {
        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Column name is required");
        }
        return name.trim();
    }

    private static ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Column not found");
    }
}
