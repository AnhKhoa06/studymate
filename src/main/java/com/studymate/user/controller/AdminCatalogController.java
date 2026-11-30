package com.studymate.user.controller;

import com.studymate.user.dto.CatalogImportResultDto;
import com.studymate.user.dto.CatalogSubjectDto;
import com.studymate.user.dto.FacultyOptionDto;
import com.studymate.user.service.AcademicCatalogService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/admin/catalog")
@PreAuthorize("hasRole('ADMIN')")
public class AdminCatalogController {

    private static final int PAGE_SIZE = 20;

    private final AcademicCatalogService catalogService;

    public AdminCatalogController(AcademicCatalogService catalogService) {
        this.catalogService = catalogService;
    }

    @GetMapping
    public String viewCatalog(@RequestParam(name = "faculty", required = false) String faculty,
                              @RequestParam(name = "q", required = false) String keyword,
                              @RequestParam(name = "page", defaultValue = "0") int page,
                              Model model) {
        int safePage = Math.max(0, page);
        Pageable pageable = PageRequest.of(safePage, PAGE_SIZE);

        List<FacultyOptionDto> faculties = catalogService.getAllFacultiesWithCount();
        Page<CatalogSubjectDto> subjectsPage = catalogService.searchCatalogSubjects(faculty, keyword, pageable);
        long totalSubjects = faculties.stream().mapToLong(FacultyOptionDto::subjectCount).sum();

        model.addAttribute("faculties", faculties);
        model.addAttribute("subjectsPage", subjectsPage);
        model.addAttribute("totalSubjects", totalSubjects);
        model.addAttribute("selectedFaculty", faculty != null ? faculty.trim() : "");
        model.addAttribute("keyword", keyword != null ? keyword.trim() : "");
        return "admin/catalog";
    }

    @PostMapping("/import")
    public String importCatalog(@RequestParam("file") MultipartFile file,
                                RedirectAttributes redirectAttributes) {
        try {
            CatalogImportResultDto result = catalogService.importCsv(file);
            redirectAttributes.addFlashAttribute("importResult", result);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Import hoàn tất: +" + result.facultiesAdded() + " khoa/ngành, +"
                            + result.subjectsAdded() + " học phần mới, cập nhật "
                            + result.subjectsUpdated() + " học phần.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/catalog";
    }

    @GetMapping("/sample.csv")
    public ResponseEntity<byte[]> downloadSampleCsv() {
        byte[] csvBytes = catalogService.generateSampleCsv();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"qnu_catalog_sample.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csvBytes);
    }

    @PostMapping("/subjects/{id}/delete")
    public String deleteSubject(@PathVariable("id") Long id,
                                RedirectAttributes redirectAttributes) {
        try {
            catalogService.deleteSubject(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa học phần khỏi danh mục.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/catalog";
    }

    @PostMapping("/faculties/{id}/delete")
    public String deleteFaculty(@PathVariable("id") Long id,
                                RedirectAttributes redirectAttributes) {
        try {
            catalogService.deleteFaculty(id);
            redirectAttributes.addFlashAttribute("successMessage", "Đã xóa khoa/ngành và các học phần liên quan.");
        } catch (IllegalArgumentException ex) {
            redirectAttributes.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/admin/catalog";
    }
}
