package com.wol.backend.dto;

public record PendingBulkDelete(String group, String date, String startDate, String endDate,
                                Integer timeSlot, String subject) {

    public PendingBulkDelete(String group, String date, String subject) {
        this(group, date, null, null, null, subject);
    }
}
