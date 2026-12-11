package com.spindletrack.admin.controller;

import com.spindletrack.admin.service.AdminUserDirectoryService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class AdminUserController {
    private final AdminUserDirectoryService users;
    public AdminUserController(AdminUserDirectoryService users) { this.users = users; }

    @GetMapping
    public AdminUserDirectoryService.UserPage list(@RequestParam(required = false) String role,
            @RequestParam(defaultValue = "0") int page) {
        return users.list(role, page);
    }

    @GetMapping("/{userId}")
    public AdminUserDirectoryService.UserDetail detail(@PathVariable String userId) {
        return users.detail(userId);
    }
}
