package com.wol.backend.controller;

import com.wol.backend.dto.graph.JointLectureCandidate;
import com.wol.backend.dto.graph.MergeJointLectureRequest;
import com.wol.backend.dto.graph.ScheduleGraphResponse;
import com.wol.backend.service.ScheduleGraphService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin/schedule")
public class AdminScheduleGraphController {

    private final ScheduleGraphService scheduleGraphService;

    public AdminScheduleGraphController(ScheduleGraphService scheduleGraphService) {
        this.scheduleGraphService = scheduleGraphService;
    }

    @GetMapping("/graph")
    public ScheduleGraphResponse graph(@RequestParam(required = false) UUID versionId) {
        return scheduleGraphService.build(versionId);
    }

    @GetMapping("/graph/joint-lectures")
    public List<JointLectureCandidate> jointLectures(@RequestParam(required = false) UUID versionId) {
        return scheduleGraphService.jointLectureCandidates(versionId);
    }

    @PostMapping("/joint-lectures/merge")
    public JointLectureCandidate mergeJointLectures(@RequestBody MergeJointLectureRequest request) {
        return scheduleGraphService.mergeJointLecture(request.entryIds());
    }
}
