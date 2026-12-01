package com.example.sagademo.model;

import java.util.List;

public record ParticipantSnapshot(String service, int activeRecords, List<String> records) {
}
