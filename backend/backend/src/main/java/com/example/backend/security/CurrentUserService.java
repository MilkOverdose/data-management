package com.example.backend.security;

import com.example.backend.model.Dataset;
import com.example.backend.model.User;
import com.example.backend.repository.DatasetRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CurrentUserService {

    private final DatasetRepository datasetRepository;

    public CurrentUserService(DatasetRepository datasetRepository) {
        this.datasetRepository = datasetRepository;
    }

    public User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof User user)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        }
        return user;
    }

    public Dataset getOwnedDataset(Long datasetId) {
        User user = getCurrentUser();
        return datasetRepository.findByIdAndOwnerId(datasetId, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Dataset not found"));
    }
}
