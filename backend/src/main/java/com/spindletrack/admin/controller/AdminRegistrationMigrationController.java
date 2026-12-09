package com.spindletrack.admin.controller;

import com.spindletrack.admin.service.RegistrationMigrationService;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/registration-migration")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
public class AdminRegistrationMigrationController {
    private final RegistrationMigrationService migration;

    public AdminRegistrationMigrationController(RegistrationMigrationService migration) {
        this.migration = migration;
    }

    @PostMapping
    public RegistrationMigrationService.MigrationReport run(@RequestParam(defaultValue = "true") boolean dryRun) {
        return migration.run(dryRun);
    }
}
