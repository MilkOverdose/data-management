package com.example.backend.controller;

import com.example.backend.dto.SummaryDtos.DatasetSummary;
import com.example.backend.security.CurrentUserService;
import com.example.backend.service.SummaryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/datasets/{datasetId}/summary")
public class SummaryController {

    private final SummaryService summaries;
    private final CurrentUserService currentUser;

    public SummaryController(SummaryService summaries, CurrentUserService currentUser) {
        this.summaries = summaries;
        this.currentUser = currentUser;
    }

    @GetMapping
    public DatasetSummary summary(@PathVariable Long datasetId) {
        currentUser.getOwnedDataset(datasetId);
        return summaries.summarize(datasetId);
    }
}
