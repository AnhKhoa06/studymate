package com.studymate.matching.service;

import com.studymate.matching.dto.AiMatchSearchPlan;
import com.studymate.user.dto.AssistantResponseDto;
import com.studymate.user.dto.CatalogSubjectDto;
import com.studymate.user.dto.ProfileViewDto;
import com.studymate.user.entity.AcademicLevel;
import com.studymate.user.entity.AiRequestType;
import com.studymate.user.entity.StudyGoal;
import com.studymate.user.service.AcademicCatalogService;
import com.studymate.user.service.AssistantService;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class MatchingAiSearchService {

    private static final Pattern JSON_STRING_FIELD =
            Pattern.compile("\"%s\"\\s*:\\s*\"([^\"]*)\"", Pattern.CASE_INSENSITIVE);

    private final AssistantService assistantService;
    private final AcademicCatalogService academicCatalogService;

    public MatchingAiSearchService(AssistantService assistantService,
                                   AcademicCatalogService academicCatalogService) {
        this.assistantService = assistantService;
        this.academicCatalogService = academicCatalogService;
    }

    public AiMatchSearchPlan interpretQuery(Long userId, String rawQuery, List<String> availableFaculties) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return AiMatchSearchPlan.empty();
        }
        String cleanQuery = rawQuery.trim();
        List<String> faculties = availableFaculties != null ? availableFaculties : List.of();
        String prompt = buildPrompt(cleanQuery, faculties);

        AssistantResponseDto response = assistantService.runPrompt(
                userId,
                AiRequestType.STUDY_QA,
                "AI tìm bạn học: " + cleanQuery,
                prompt,
                () -> "FALLBACK"
        );

        if (response.fallbackUsed() || "FALLBACK".equals(response.answer())) {
            return fallbackParse(cleanQuery, faculties, true, response.rateLimited());
        }

        AiMatchSearchPlan parsed = parseJsonPlan(response.answer(), faculties, response.rateLimited());
        if (parsed != null) {
            return parsed;
        }
        return fallbackParse(cleanQuery, faculties, true, response.rateLimited());
    }

    public int calculateRelevanceBonus(ProfileViewDto candidate, AiMatchSearchPlan plan) {
        if (candidate == null || plan == null) {
            return 0;
        }
        int bonus = 0;
        if (plan.preferredGoal() != null && plan.preferredGoal() == candidate.studyGoal()) {
            bonus += 15;
        }
        if (plan.preferredLevel() != null && plan.preferredLevel() == candidate.academicLevel()) {
            bonus += 10;
        }
        if (plan.preferredDays() != null && !plan.preferredDays().isEmpty()
                && candidate.availabilitySlots() != null) {
            Set<Integer> candidateDays = candidate.availabilitySlots().stream()
                    .filter(s -> s != null && s.getDayOfWeek() != null)
                    .map(s -> s.getDayOfWeek())
                    .collect(java.util.stream.Collectors.toSet());
            long matchedDays = plan.preferredDays().stream().filter(candidateDays::contains).count();
            bonus += (int) (matchedDays * 8);
        }
        return bonus;
    }

    private String buildPrompt(String query, List<String> faculties) {
        String facultyList = faculties.isEmpty() ? "(không có)" : String.join(", ", faculties);
        return "Bạn là bộ phân tích truy vấn tìm bạn học nhóm trên StudyMate.\n"
                + "Danh sách khoa hợp lệ: [" + facultyList + "].\n"
                + "Giá trị studyGoal hợp lệ: EXAM_PREP, PROJECT, HOMEWORK, RESEARCH, SKILL_UP.\n"
                + "Giá trị academicLevel hợp lệ: BEGINNER, INTERMEDIATE, ADVANCED.\n"
                + "Hãy trích xuất từ câu sau và CHỈ trả về JSON hợp lệ (không giải thích thêm):\n"
                + "{\"faculty\":\"tên khoa khớp nhất hoặc rỗng\","
                + "\"subject\":\"mã hoặc tên môn học ngắn gọn hoặc rỗng\","
                + "\"studyGoal\":\"một trong các giá trị hợp lệ hoặc rỗng\","
                + "\"academicLevel\":\"một trong các giá trị hợp lệ hoặc rỗng\","
                + "\"days\":[số thứ trong tuần từ 1 (Thứ 2) đến 7 (Chủ nhật)],"
                + "\"summary\":\"tóm tắt ngắn 1 câu tiếng Việt về tiêu chí AI vừa hiểu\"}\n"
                + "Câu tìm kiếm: " + query;
    }

    private AiMatchSearchPlan parseJsonPlan(String rawAnswer, List<String> faculties, boolean rateLimited) {
        if (rawAnswer == null || rawAnswer.isBlank()) {
            return null;
        }
        String facultyRaw = extractJsonString(rawAnswer, "faculty");
        String subjectRaw = extractJsonString(rawAnswer, "subject");
        String goalRaw = extractJsonString(rawAnswer, "studyGoal");
        String levelRaw = extractJsonString(rawAnswer, "academicLevel");
        String summary = extractJsonString(rawAnswer, "summary");
        List<Integer> days = extractJsonDays(rawAnswer);

        String matchedFaculty = matchFacultyName(facultyRaw, faculties);
        StudyGoal goal = parseEnum(StudyGoal.class, goalRaw);
        AcademicLevel level = parseEnum(AcademicLevel.class, levelRaw);
        String subject = subjectRaw != null ? subjectRaw.trim() : "";

        if (matchedFaculty.isEmpty() && subject.isEmpty() && goal == null && level == null && days.isEmpty()) {
            return null;
        }
        String finalSummary = (summary != null && !summary.isBlank())
                ? summary.trim()
                : buildSummaryText(matchedFaculty, subject, goal, level, days);
        return new AiMatchSearchPlan(matchedFaculty, subject, goal, level, days, finalSummary, false, rateLimited);
    }

    private AiMatchSearchPlan fallbackParse(String query,
                                            List<String> faculties,
                                            boolean usedFallback,
                                            boolean rateLimited) {
        String normalized = normalize(query);
        String matchedFaculty = detectFaculty(normalized, faculties);
        StudyGoal goal = detectGoal(normalized);
        AcademicLevel level = detectLevel(normalized);
        List<Integer> days = detectDays(normalized);
        String subject = detectSubject(query, normalized, matchedFaculty);
        String summary = buildSummaryText(matchedFaculty, subject, goal, level, days);

        return new AiMatchSearchPlan(
                matchedFaculty,
                subject,
                goal,
                level,
                days,
                summary,
                usedFallback,
                rateLimited
        );
    }

    private String detectFaculty(String normalizedQuery, List<String> faculties) {
        for (String faculty : faculties) {
            if (normalizedQuery.contains(normalize(faculty))) {
                return faculty;
            }
        }
        if (normalizedQuery.contains("cntt") || normalizedQuery.contains("cong nghe thong tin")) {
            return findFacultyContaining(faculties, "cong nghe thong tin");
        }
        if (normalizedQuery.contains("ktpm") || normalizedQuery.contains("ky thuat phan mem")) {
            return findFacultyContaining(faculties, "phan mem");
        }
        if (normalizedQuery.contains("khmt") || normalizedQuery.contains("khoa hoc may tinh")) {
            return findFacultyContaining(faculties, "khoa hoc may tinh");
        }
        if (normalizedQuery.contains("httt") || normalizedQuery.contains("he thong thong tin")) {
            return findFacultyContaining(faculties, "he thong thong tin");
        }
        if (normalizedQuery.contains("attt") || normalizedQuery.contains("an toan thong tin")) {
            return findFacultyContaining(faculties, "an toan thong tin");
        }
        return "";
    }

    private String findFacultyContaining(List<String> faculties, String needle) {
        return faculties.stream()
                .filter(f -> normalize(f).contains(needle))
                .findFirst()
                .orElse("");
    }

    private StudyGoal detectGoal(String normalizedQuery) {
        if (normalizedQuery.contains("on thi") || normalizedQuery.contains("cuoi ky") || normalizedQuery.contains("giua ky")) {
            return StudyGoal.EXAM_PREP;
        }
        if (normalizedQuery.contains("do an") || normalizedQuery.contains("project") || normalizedQuery.contains("btl")) {
            return StudyGoal.PROJECT;
        }
        if (normalizedQuery.contains("bai tap") || normalizedQuery.contains("homework")) {
            return StudyGoal.HOMEWORK;
        }
        if (normalizedQuery.contains("nghien cuu") || normalizedQuery.contains("luan van")) {
            return StudyGoal.RESEARCH;
        }
        if (normalizedQuery.contains("thuc hanh") || normalizedQuery.contains("ky nang") || normalizedQuery.contains("luyen")) {
            return StudyGoal.SKILL_UP;
        }
        return null;
    }

    private AcademicLevel detectLevel(String normalizedQuery) {
        if (normalizedQuery.contains("moi bat dau") || normalizedQuery.contains("co ban") || normalizedQuery.contains("mat goc")) {
            return AcademicLevel.BEGINNER;
        }
        if (normalizedQuery.contains("trung binh") || normalizedQuery.contains("kha")) {
            return AcademicLevel.INTERMEDIATE;
        }
        if (normalizedQuery.contains("nang cao") || normalizedQuery.contains("gioi") || normalizedQuery.contains("chuyen sau")) {
            return AcademicLevel.ADVANCED;
        }
        return null;
    }

    private List<Integer> detectDays(String normalizedQuery) {
        Set<Integer> days = new LinkedHashSet<>();
        if (normalizedQuery.matches(".*\\b(thu 2|t2)\\b.*")) days.add(1);
        if (normalizedQuery.matches(".*\\b(thu 3|t3)\\b.*")) days.add(2);
        if (normalizedQuery.matches(".*\\b(thu 4|t4)\\b.*")) days.add(3);
        if (normalizedQuery.matches(".*\\b(thu 5|t5)\\b.*")) days.add(4);
        if (normalizedQuery.matches(".*\\b(thu 6|t6)\\b.*")) days.add(5);
        if (normalizedQuery.matches(".*\\b(thu 7|t7)\\b.*")) days.add(6);
        if (normalizedQuery.matches(".*\\b(chu nhat|cn)\\b.*")) days.add(7);
        return new ArrayList<>(days);
    }

    private String detectSubject(String rawQuery, String normalizedQuery, String matchedFaculty) {
        var catalogPage = academicCatalogService
                .searchCatalogSubjects(matchedFaculty.isEmpty() ? null : matchedFaculty, null, PageRequest.of(0, 100));
        List<CatalogSubjectDto> catalogSubjects = (catalogPage != null && catalogPage.getContent() != null)
                ? catalogPage.getContent()
                : List.of();
        for (CatalogSubjectDto subject : catalogSubjects) {
            if (subject.subjectCode() != null && !subject.subjectCode().isBlank()
                    && normalizedQuery.contains(normalize(subject.subjectCode()))) {
                return subject.subjectCode();
            }
            if (subject.subjectName() != null && !subject.subjectName().isBlank()
                    && normalizedQuery.contains(normalize(subject.subjectName()))) {
                return subject.subjectName();
            }
        }
        if (normalizedQuery.contains("oop") || normalizedQuery.contains("huong doi tuong")) {
            return "OOP";
        }
        if (normalizedQuery.contains("csdl") || normalizedQuery.contains("co so du lieu")) {
            return "Cơ sở dữ liệu";
        }
        if (normalizedQuery.contains("ctdl") || normalizedQuery.contains("cau truc du lieu")) {
            return "Cấu trúc dữ liệu";
        }
        if (normalizedQuery.contains("java")) {
            return "Java";
        }
        if (normalizedQuery.contains("web")) {
            return "Web";
        }
        // Neu khong khop tu khoa mon ro rang, tra ve chuoi ngan neu user chi nhap ten mon
        return rawQuery.length() <= 40 && !normalizedQuery.contains("tim ban") ? rawQuery.trim() : "";
    }

    private String buildSummaryText(String faculty,
                                    String subject,
                                    StudyGoal goal,
                                    AcademicLevel level,
                                    List<Integer> days) {
        List<String> parts = new ArrayList<>();
        if (faculty != null && !faculty.isBlank()) {
            parts.add("Khoa: " + faculty);
        }
        if (subject != null && !subject.isBlank()) {
            parts.add("Môn: " + subject);
        }
        if (goal != null) {
            parts.add("Mục tiêu: " + goal.getLabel());
        }
        if (level != null) {
            parts.add("Trình độ: " + level.getLabel());
        }
        if (days != null && !days.isEmpty()) {
            parts.add("Lịch rảnh: " + days.stream().map(this::dayLabel).collect(java.util.stream.Collectors.joining(", ")));
        }
        if (parts.isEmpty()) {
            return "Chưa tách được bộ lọc cụ thể, đang xếp hạng theo mức độ phù hợp chung với hồ sơ của bạn.";
        }
        return String.join(" · ", parts);
    }

    private String dayLabel(int day) {
        return day == 7 ? "Chủ nhật" : "Thứ " + (day + 1);
    }

    private String matchFacultyName(String candidate, List<String> faculties) {
        if (candidate == null || candidate.isBlank()) {
            return "";
        }
        String normCandidate = normalize(candidate);
        for (String faculty : faculties) {
            if (normalize(faculty).equals(normCandidate) || normalize(faculty).contains(normCandidate)) {
                return faculty;
            }
        }
        return "";
    }

    private String extractJsonString(String json, String field) {
        Pattern pattern = Pattern.compile(String.format(JSON_STRING_FIELD.pattern(), Pattern.quote(field)),
                Pattern.CASE_INSENSITIVE);
        Matcher matcher = pattern.matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }

    private List<Integer> extractJsonDays(String json) {
        Matcher matcher = Pattern.compile("\"days\"\\s*:\\s*\\[([^\\]]*)\\]", Pattern.CASE_INSENSITIVE).matcher(json);
        if (!matcher.find()) {
            return List.of();
        }
        List<Integer> days = new ArrayList<>();
        Matcher numMatcher = Pattern.compile("[1-7]").matcher(matcher.group(1));
        while (numMatcher.find()) {
            int val = Integer.parseInt(numMatcher.group());
            if (!days.contains(val)) {
                days.add(val);
            }
        }
        return days;
    }

    private <E extends Enum<E>> E parseEnum(Class<E> enumClass, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(enumClass, value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String normalize(String input) {
        if (input == null) {
            return "";
        }
        String nfd = Normalizer.normalize(input, Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .trim();
    }
}
