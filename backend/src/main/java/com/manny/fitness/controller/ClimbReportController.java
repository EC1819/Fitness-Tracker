package com.manny.fitness.controller;

import com.manny.fitness.dto.ClimbProgressRow;
import com.manny.fitness.dto.PyramidRow;
import com.manny.fitness.service.ClimbReportService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Read-only climbing reports. Both return 200 with a list, which is [] when there is nothing to report.
@RestController
@RequestMapping("/api/climbs")
public class ClimbReportController {

    private final ClimbReportService service;

    public ClimbReportController(ClimbReportService service) {
        this.service = service;
    }

    @GetMapping("/pyramid")
    public List<PyramidRow> pyramid() {
        return service.pyramid();
    }

    @GetMapping("/progress")
    public List<ClimbProgressRow> progress() {
        return service.progress();
    }
}
