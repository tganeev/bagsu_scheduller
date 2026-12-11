package com.wol.backend.controller;

import com.wol.backend.dto.BulkDeleteResult;
import com.wol.backend.service.DirectoryBulkDeleteService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
public class AdminDirectoryBulkController {

    private final DirectoryBulkDeleteService directoryBulkDeleteService;

    public AdminDirectoryBulkController(DirectoryBulkDeleteService directoryBulkDeleteService) {
        this.directoryBulkDeleteService = directoryBulkDeleteService;
    }

    @DeleteMapping("/groups/bulk")
    public BulkDeleteResult deleteGroups(@RequestBody List<UUID> ids) {
        return directoryBulkDeleteService.deleteGroups(ids);
    }

    @DeleteMapping("/teachers/bulk")
    public BulkDeleteResult deleteTeachers(@RequestBody List<UUID> ids) {
        return directoryBulkDeleteService.deleteTeachers(ids);
    }

    @DeleteMapping("/rooms/bulk")
    public BulkDeleteResult deleteRooms(@RequestBody List<UUID> ids) {
        return directoryBulkDeleteService.deleteRooms(ids);
    }

    @DeleteMapping("/time-slots/bulk")
    public BulkDeleteResult deleteTimeSlots(@RequestBody List<UUID> ids) {
        return directoryBulkDeleteService.deleteTimeSlots(ids);
    }
}
