package io.flowguard.controller;

import io.flowguard.dto.UserPlanDtos.*;
import io.flowguard.security.ClientIpResolver;
import io.flowguard.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/plans")
    public List<SubscriptionPlanDto> listPlans() {
        return userService.listPlans();
    }

    @GetMapping("/users")
    public List<ConsumerUserDto> listUsers() {
        return userService.listUsers();
    }

    @PostMapping("/users")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<ConsumerUserDto> createUser(
            @Valid @RequestBody CreateUserRequest request,
            Authentication auth,
            HttpServletRequest httpReq) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.createUser(request, auth.getName(), ClientIpResolver.resolve(httpReq)));
    }

    @PatchMapping("/users/{userCode}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ConsumerUserDto updateStatus(
            @PathVariable String userCode,
            @Valid @RequestBody UpdateUserStatusRequest request,
            Authentication auth,
            HttpServletRequest httpReq) {
        return userService.updateStatus(userCode, request.accountStatus(), auth.getName(), ClientIpResolver.resolve(httpReq));
    }

    @PatchMapping("/users/{userCode}/plan")
    @PreAuthorize("hasRole('ADMIN')")
    public ConsumerUserDto updatePlan(
            @PathVariable String userCode,
            @Valid @RequestBody UpdateUserPlanRequest request,
            Authentication auth,
            HttpServletRequest httpReq) {
        return userService.updatePlan(userCode, request.plan(), auth.getName(), ClientIpResolver.resolve(httpReq));
    }
}
