package com.studymate.insight.controller;

import com.studymate.insight.dto.ManagerDashboardDto;
import com.studymate.insight.service.DashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.List;

@Controller
@RequestMapping("/manager/dashboard")
@PreAuthorize("hasRole('MANAGER')")
public class ManagerDashboardController {

    private static final List<Integer> ALLOWED_DAY_WINDOWS = List.of(7, 30, 90);

    private final DashboardService dashboardService;

    public ManagerDashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping
    public String viewDashboard(
            @RequestParam(name = "days", defaultValue = "7") int days,
            Model model) {
        ManagerDashboardDto dashboard = dashboardService.getManagerDashboard(days);
        model.addAttribute("dashboard", dashboard);
        model.addAttribute("selectedDays", dashboard.days());
        model.addAttribute("dayOptions", ALLOWED_DAY_WINDOWS);
        return "manager/dashboard";
    }
}
