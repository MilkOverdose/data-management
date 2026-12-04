package com.example.backend.controller;

import com.example.backend.dto.ImportDtos;
import com.example.backend.service.ImportService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/imports")
public class ImportController {

    private final ImportService service;

    public ImportController(ImportService service) {
        this.service = service;
    }

    @PostMapping("/preview")
    public ImportDtos.PreviewResponse preview(@RequestPart("file") MultipartFile file,
                                              @RequestParam(value = "sheet", required = false) String sheet) {
        return service.preview(file, sheet);
    }

    @PostMapping
    public ImportDtos.ImportSummary importFile(@RequestPart("file") MultipartFile file,
                                               @RequestParam(value = "sheet", required = false) String sheet,
                                               @RequestParam("datasetName") String datasetName,
                                               @RequestPart("mappings") List<ImportDtos.ColumnMapping> mappings) {
        return service.importFile(file, sheet, datasetName, mappings);
    }

    @GetMapping
    public List<ImportDtos.ImportJobDto> history() {
        return service.history();
    }
}