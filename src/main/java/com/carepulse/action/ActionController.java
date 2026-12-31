package com.carepulse.action;

import com.carepulse.action.ActionService.ActionResult;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/actions")
public class ActionController {

    public record ActionRequest(@NotBlank String patientRef, @NotNull ActionType actionType, String referenceId) {
    }

    private final ActionService service;

    public ActionController(ActionService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ActionResult record(@Valid @RequestBody ActionRequest r) {
        return service.record(r.patientRef(), r.actionType(), r.referenceId());
    }
}
