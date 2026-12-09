package io.flowguard.controller;

import io.flowguard.dto.PolicyDtos.PolicyDto;
import io.flowguard.dto.PolicyDtos.SavePolicyRequest;
import io.flowguard.security.ClientIpResolver;
import io.flowguard.service.PolicyService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/policies")
public class PolicyController {

    private final PolicyService policyService;

    public PolicyController(PolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    public List<PolicyDto> list(@RequestParam(required = false) String environment) {
        return policyService.listPolicies(environment);
    }

    @GetMapping("/{policyCode}")
    public PolicyDto get(@PathVariable String policyCode) {
        return policyService.getPolicy(policyCode);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<PolicyDto> create(
            @Valid @RequestBody SavePolicyRequest request,
            Authentication auth,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(policyService.createPolicy(request, auth.getName(), ClientIpResolver.resolve(httpReq)));
    }

    @PutMapping("/{policyCode}")
    @PreAuthorize("hasRole('ADMIN')")
    public PolicyDto update(
            @PathVariable String policyCode,
            @Valid @RequestBody SavePolicyRequest request,
            Authentication auth,
            HttpServletRequest httpReq) {
        return policyService.updatePolicy(policyCode, request, auth.getName(), ClientIpResolver.resolve(httpReq));
    }

    @PatchMapping("/{policyCode}/toggle")
    @PreAuthorize("hasRole('ADMIN')")
    public PolicyDto toggle(
            @PathVariable String policyCode,
            Authentication auth,
            HttpServletRequest httpReq) {
        return policyService.toggleStatus(policyCode, auth.getName(), ClientIpResolver.resolve(httpReq));
    }

    @DeleteMapping("/{policyCode}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> delete(
            @PathVariable String policyCode,
            Authentication auth,
            HttpServletRequest httpReq) {
        policyService.deletePolicy(policyCode, auth.getName(), ClientIpResolver.resolve(httpReq));
        return ResponseEntity.noContent().build();
    }
}
