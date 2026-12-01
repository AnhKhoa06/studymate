package com.studymate.user.controller;

import com.studymate.chat.service.NotificationService;
import com.studymate.common.security.CurrentUserView;
import com.studymate.common.security.SecurityUtils;
import com.studymate.insight.dto.WeeklyScheduleDto;
import com.studymate.insight.service.WeeklyScheduleService;
import com.studymate.room.dto.BookingDto;
import com.studymate.room.entity.BookingStatus;
import com.studymate.room.service.BookingService;
import com.studymate.user.dto.RegisterRequest;
import com.studymate.user.entity.Role;
import com.studymate.user.service.UserService;
import com.studymate.user.service.UserService.EmailAlreadyExistsException;
import com.studymate.user.service.UserService.PasswordMismatchException;
import com.studymate.user.service.UserService.PasswordTooLongException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;

@Controller
public class AuthController {

    private final UserService userService;
    private final BookingService bookingService;
    private final NotificationService notificationService;
    private final WeeklyScheduleService weeklyScheduleService;

    public AuthController(UserService userService,
                          BookingService bookingService,
                          NotificationService notificationService,
                          WeeklyScheduleService weeklyScheduleService) {
        this.userService = userService;
        this.bookingService = bookingService;
        this.notificationService = notificationService;
        this.weeklyScheduleService = weeklyScheduleService;
    }

    @GetMapping("/login")
    public String loginPage(HttpServletRequest request) {
        // Buoc tao session truoc khi Thymeleaf render form (tranh IllegalStateException CSRF)
        request.getSession(true);
        return "auth/login";
    }

    @GetMapping("/register")
    public String registerPage(HttpServletRequest request, Model model) {
        // Buoc tao session truoc khi Thymeleaf render form (tranh IllegalStateException CSRF)
        request.getSession(true);
        model.addAttribute("registerRequest", new RegisterRequest());
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(
            @Valid @ModelAttribute("registerRequest") RegisterRequest request,
            BindingResult bindingResult,
            Model model) {

        // Kiem tra loi validation truoc
        if (bindingResult.hasErrors()) {
            return "auth/register";
        }

        try {
            userService.register(request);
            return "redirect:/login?registered";
        } catch (PasswordTooLongException e) {
            bindingResult.rejectValue("password", "tooLong", e.getMessage());
            return "auth/register";
        } catch (PasswordMismatchException e) {
            bindingResult.rejectValue("confirmPassword", "mismatch", "Mật khẩu nhập lại không khớp");
            return "auth/register";
        } catch (EmailAlreadyExistsException e) {
            bindingResult.rejectValue("email", "duplicate", "Email này đã được sử dụng");
            return "auth/register";
        } catch (DataIntegrityViolationException e) {
            // Hai request cung email chay dong thoi vuot qua kiem tra existsByEmail
            bindingResult.rejectValue("email", "duplicate", "Email này đã được sử dụng");
            return "auth/register";
        }
    }

    @GetMapping("/")
    public String home(
            @RequestParam(name = "week", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate weekDate,
            Model model) {
        CurrentUserView currentUser = SecurityUtils.getCurrentUserView().orElse(null);
        if (currentUser != null) {
            model.addAttribute("fullName", currentUser.fullName());
            model.addAttribute("role", currentUser.role());
            Long userId = SecurityUtils.getCurrentUserId().orElse(null);
            Role role = SecurityUtils.getCurrentRole().orElse(null);
            if (userId != null && role == Role.STUDENT) {
                LocalDateTime now = LocalDateTime.now();
                List<BookingDto> upcomingBookings = bookingService
                        .findStudentBookings(userId, null, PageRequest.of(0, 10))
                        .getContent()
                        .stream()
                        .filter(b -> (b.status() == BookingStatus.APPROVED || b.status() == BookingStatus.PENDING)
                                && b.endTime().isAfter(now))
                        .sorted(Comparator.comparing(BookingDto::startTime))
                        .limit(4)
                        .toList();
                model.addAttribute("upcomingBookings", upcomingBookings);
                model.addAttribute("recentNotifications", notificationService
                        .getNotifications(userId, false, PageRequest.of(0, 5))
                        .getContent());
                WeeklyScheduleDto miniSchedule = weeklyScheduleService.getMiniWeeklySchedule(userId, weekDate);
                model.addAttribute("miniWeeklySchedule", miniSchedule);
                LocalDate currentWeekStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                String miniScheduleTitle = miniSchedule.weekStart().isBefore(currentWeekStart)
                        ? "Lịch tuần trước"
                        : (miniSchedule.weekStart().isAfter(currentWeekStart) ? "Lịch tuần sau" : "Lịch tuần này");
                model.addAttribute("miniScheduleTitle", miniScheduleTitle);
            }
        }
        return "index";
    }
}
