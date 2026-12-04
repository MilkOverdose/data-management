package com.example.backend.dto;

import java.util.Map;

public record RecordDto(Long id, Map<String, Object> data) {
}