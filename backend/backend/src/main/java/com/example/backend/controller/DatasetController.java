package com.example.backend.controller;

import com.example.backend.dto.Dtos;
import com.example.backend.model.Dataset;
import com.example.backend.model.User;
import com.example.backend.repository.DataRecordRepository;
import com.example.backend.repository.DatasetColumnRepository;
import com.example.backend.repository.DatasetRepository;
import com.example.backend.security.CurrentUserService;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/datasets")
public class DatasetController {

    private final DatasetRepository datasets;
    private final DatasetColumnRepository columns;
    private final DataRecordRepository records;
    private final CurrentUserService currentUser;

    public DatasetController(DatasetRepository datasets,
                             DatasetColumnRepository columns,
                             DataRecordRepository records,
                             CurrentUserService currentUser) {
        this.datasets = datasets;
        this.columns = columns;
        this.records = records;
        this.currentUser = currentUser;
    }

    @GetMapping
    public List<Dtos.DatasetDto> list() {
        User owner = currentUser.getCurrentUser();
        return datasets.findAllByOwnerId(owner.getId()).stream().map(this::toDto).toList();
    }

    @PostMapping
    public Dtos.DatasetDto create(@RequestBody Dtos.NameRequest req) {
        User owner = currentUser.getCurrentUser();
        Dataset dataset = new Dataset(clean(req.name()));
        dataset.setOwner(owner);
        return toDto(datasets.save(dataset));
    }

    @PutMapping("/{id}")
    public Dtos.DatasetDto rename(@PathVariable Long id, @RequestBody Dtos.NameRequest req) {
        Dataset dataset = currentUser.getOwnedDataset(id);
        dataset.setName(clean(req.name()));
        return toDto(datasets.save(dataset));
    }

    @DeleteMapping("/{id}")
    @Transactional
    public void delete(@PathVariable Long id) {
        Dataset dataset = currentUser.getOwnedDataset(id);
        records.deleteByDatasetId(dataset.getId());
        columns.deleteByDatasetId(dataset.getId());
        datasets.delete(dataset);
    }

    private Dtos.DatasetDto toDto(Dataset d) {
        return new Dtos.DatasetDto(d.getId(), d.getName(),
                records.countByDatasetId(d.getId()), d.getCreatedAt());
    }

    private static String clean(String name) {
        if (name == null || name.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Name is required");
        }
        return name.trim();
    }
}
