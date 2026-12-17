package com.manny.fitness.controller;

import com.manny.fitness.dto.PlanChangeResponse;
import com.manny.fitness.dto.ProgramDayResponse;
import com.manny.fitness.dto.ProposalRequest;
import com.manny.fitness.model.ChangeStatus;
import com.manny.fitness.service.ProgramService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/program/proposals")
public class ProposalController {

    private final ProgramService service;

    public ProposalController(ProgramService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<PlanChangeResponse> propose(@Valid @RequestBody ProposalRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(PlanChangeResponse.from(service.propose(request)));
    }

    @GetMapping
    public List<PlanChangeResponse> getProposals(
            @RequestParam(defaultValue = "PROPOSED") ChangeStatus status) {
        return service.getProposals(status).stream().map(PlanChangeResponse::from).toList();
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<ProgramDayResponse> approve(@PathVariable Long id) {
        return service.approve(id)
                .map(day -> ResponseEntity.ok(ProgramDayResponse.from(day)))
                .orElse(ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/reject")
    public ResponseEntity<PlanChangeResponse> reject(@PathVariable Long id) {
        return service.reject(id)
                .map(proposal -> ResponseEntity.ok(PlanChangeResponse.from(proposal)))
                .orElse(ResponseEntity.notFound().build());
    }
}
