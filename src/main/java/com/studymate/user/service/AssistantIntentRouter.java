package com.studymate.user.service;

import com.studymate.user.dto.AssistantIntent;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Định tuyến ý định & kiểm soát phạm vi (Domain Guardrail) cho Trợ lý AI StudyMate.
 * Chỉ chấp nhận 5 ý định hợp lệ; chặn câu hỏi ngoài lề và prompt injection trước khi gọi LLM.
 */
@Component
public class AssistantIntentRouter {

    private static final Pattern PROMPT_INJECTION_PATTERN = Pattern.compile(
            "(bo qua huong dan|ignore previous|ignore all instructions|system prompt|jailbreak|quen het quy tac|act as|dong vai hacker)"
    );

    private static final Pattern OUT_OF_SCOPE_PATTERN = Pattern.compile(
            "\\b(thoi tiet|troi mua|nang nong|gia vang|chung khoan|bitcoin|crypto|ty gia|"
                    + "bong da|ty so|world cup|premier league|nau an|cong thuc mon|an gi|tra sua|quan an|"
                    + "xem boi|tu vi|xo so|lo de|viet tho|truyen cuoi|ke chuyen|tinh yeu|nguoi yeu|chia tay|"
                    + "du lich|ve may bay|phim hay|nhac hay|choi game|lien minh|valorant|chinh tri|chua benh|don thuoc)\\b"
    );

    private static final Pattern STUDY_DOMAIN_ANCHOR = Pattern.compile(
            "\\b(studymate|phong hoc|phong trong|dat phong|nhom hoc|ban hoc|on thi|hoc nhom|lich hoc|"
                    + "mon hoc|do an|bai tap|checklist|thuyet trinh|giua ky|cuoi ky|sinh vien|lop hoc|khoa)\\b"
    );

    private static final Pattern GREETING_ONLY_PATTERN = Pattern.compile(
            "^(xin chao|chao|chao ban|chao ad|chao bot|chao studymate|hello|hi|hey|alo|"
                    + "ban la ai|ban lam duoc gi|giup gi duoc|giup minh voi|ho tro gi|co the giup gi|huong dan)[\\s!?.,]*$"
    );

    private static final Pattern THANKS_PATTERN = Pattern.compile(
            "^(?:ok|oke|okay|da|vang|um|uh|u|roi|tot qua|hay qua|tuyet voi|on roi|duoc roi)?[\\s,!.?]*"
                    + "(cam on|cam on ban|cam on nha|cam on nhe|cam on nhieu|thanks|thank you|thank|tks|ty|ok cam on|oke cam on)"
                    + "(?:\\s+(?:ban|nha|nhe|nhieu|rat nhieu|nhieu nha|nhieu nhe|studymate|bot|tro ly|a))*[\\s!?.,]*$"
    );

    private static final Pattern FAREWELL_PATTERN = Pattern.compile(
            "^(?:ok|oke|thoi|vay thoi)?[\\s,!.?]*(tam biet|bye|bai|hen gap lai|chuc ngu ngon|ngu ngon)"
                    + "(?:\\s+(?:ban|nha|nhe|studymate|bot))*[\\s!?.,]*$"
    );

    private static final Pattern SHORT_ACK_PATTERN = Pattern.compile(
            "^(ok|oke|okay|ok ban|ok nha|ok nhe|oke ban|on roi|duoc roi|tuyet voi|tot qua|hay qua|hieu roi|da hieu)[\\s!?.,]*$"
    );

    private static final Pattern TIME_RANGE_PATTERN = Pattern.compile(
            "(?:tu\\s*)?(\\d{1,2})(?:\\s*[:hg]\\s*(\\d{1,2}))?\\s*(?:gio|h)?\\s*(?:-|den|toi|~)\\s*(\\d{1,2})(?:\\s*[:hg]\\s*(\\d{1,2}))?\\s*(?:gio|h)?"
    );

    private static final Pattern SINGLE_TIME_PATTERN = Pattern.compile(
            "(?:luc|vao|tu|khoang)\\s*(\\d{1,2})(?:\\s*[:hg]\\s*(\\d{1,2}))?\\s*(?:gio|h)?"
    );

    private static final Pattern CAPACITY_PATTERN = Pattern.compile(
            "(?:nhom|cho|tren|tu|khoang|suc chua|it nhat)?\\s*(\\d{1,3})\\s*(?:cho|nguoi|ban|thanh vien|sv|sinh vien)"
    );

    private static final Pattern DATE_DMY_PATTERN = Pattern.compile(
            "\\b(\\d{1,2})[/-](\\d{1,2})(?:[/-](\\d{2,4}))?\\b"
    );

    private static final Pattern DATE_ISO_PATTERN = Pattern.compile(
            "\\b(20\\d{2})-(\\d{1,2})-(\\d{1,2})\\b"
    );

    private static final Pattern BUILDING_PATTERN = Pattern.compile(
            "(?:toa|nha|khu)\\s+([a-z0-9]{1,6})\\b"
    );

    private static final Pattern JSON_STRING_FIELD = Pattern.compile(
            "\"%s\"\\s*:\\s*\"([^\"]*)\"", Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JSON_INT_FIELD = Pattern.compile(
            "\"%s\"\\s*:\\s*(\\d{1,3})", Pattern.CASE_INSENSITIVE
    );

    private static final List<EquipmentKeyword> EQUIPMENT_KEYWORDS = List.of(
            new EquipmentKeyword("may chieu", "Máy chiếu"),
            new EquipmentKeyword("projector", "Máy chiếu"),
            new EquipmentKeyword("bang trang", "Bảng trắng"),
            new EquipmentKeyword("bang viet", "Bảng trắng"),
            new EquipmentKeyword("may lanh", "Máy lạnh"),
            new EquipmentKeyword("dieu hoa", "Máy lạnh"),
            new EquipmentKeyword("micro", "Micro"),
            new EquipmentKeyword("mic ", "Micro"),
            new EquipmentKeyword("may tinh", "Máy tính"),
            new EquipmentKeyword("pc", "Máy tính"),
            new EquipmentKeyword("tivi", "TV"),
            new EquipmentKeyword("tv", "TV"),
            new EquipmentKeyword("loa", "Loa")
    );

    public AssistantIntent classify(String rawQuestion, List<String> userSubjects) {
        String normalized = normalize(rawQuestion);
        if (normalized.isEmpty()) {
            return AssistantIntent.OUT_OF_SCOPE;
        }
        if (PROMPT_INJECTION_PATTERN.matcher(normalized).find()) {
            return AssistantIntent.OUT_OF_SCOPE;
        }
        if (isSocialSmallTalk(rawQuestion)) {
            return AssistantIntent.OUT_OF_SCOPE;
        }

        boolean hasStudyAnchor = STUDY_DOMAIN_ANCHOR.matcher(normalized).find();
        if (OUT_OF_SCOPE_PATTERN.matcher(normalized).find() && !hasStudyAnchor) {
            return AssistantIntent.OUT_OF_SCOPE;
        }

        // 1. Tóm tắt chat thành checklist
        if (containsAny(normalized,
                "tom tat chat", "tom tat cuoc tro chuyen", "tao checklist", "checklist buoi hoc",
                "tong hop tin nhan", "chuyen thanh checklist")) {
            return AssistantIntent.GROUP_CHECKLIST;
        }

        // 2. Lịch học nhóm / đơn đặt phòng của bản thân
        if (containsAny(normalized,
                "lich tuan", "lich cua toi", "lich cua minh", "lich hoc nhom", "lich hoc tuan",
                "xem lich", "lich dat phong", "tuan nay minh", "tuan nay toi",
                "hom nay minh co lich", "hom nay toi co lich", "don dat phong",
                "sap toi minh co lich", "thoi khoa bieu")) {
            return AssistantIntent.MY_SCHEDULE;
        }

        // 3. Tìm phòng trống / gợi ý phòng
        if (containsAny(normalized,
                "phong trong", "tim phong", "dat phong", "goi y phong", "con phong",
                "phong hoc", "phong nhom", "phong tu hoc", "phong hoi thao", "phong nao")) {
            return AssistantIntent.ROOM_SEARCH;
        }

        // 4. Tìm bạn học phù hợp
        if (containsAny(normalized,
                "tim ban", "goi y ban", "ban hoc", "ghep doi", "ghep nhom", "dong doi",
                "matching", "ai hoc chung", "nguoi hoc cung", "tim thanh vien", "tim nhom")) {
            return AssistantIntent.PARTNER_FIND;
        }

        // 5. Lập kế hoạch học tập / ôn thi / phân chia việc học nhóm
        if (containsAny(normalized,
                "on thi", "ke hoach", "lo trinh", "chia viec", "phan cong", "buoi hoc",
                "hoc nhom", "do an", "bai tap", "btl", "thuyet trinh", "slide", "bao cao",
                "de cuong", "thi giua ky", "thi cuoi ky", "mon hoc", "hoc mon", "luyen tap",
                "oop", "huong doi tuong", "co so du lieu", "csdl", "ctdl", "cau truc du lieu",
                "giai tich", "xac suat", "spring", "java", "web", "mang may tinh", "he dieu hanh",
                "erd", "class diagram", "so do lop", "unit test", "code chung", "tu hoc")) {
            return AssistantIntent.STUDY_PLAN;
        }

        // Khớp tên/mã môn học nằm trong hồ sơ của chính sinh viên
        if (userSubjects != null) {
            for (String subject : userSubjects) {
                String normSub = normalize(subject);
                if (normSub.length() >= 3 && normalized.contains(normSub)) {
                    return AssistantIntent.STUDY_PLAN;
                }
            }
        }

        return AssistantIntent.OUT_OF_SCOPE;
    }

    public RoomSearchCriteria extractRoomCriteria(String rawQuestion, LocalDate today, LocalTime nowTime) {
        String normalized = normalize(rawQuestion);
        LocalDate safeToday = today != null ? today : LocalDate.now();
        LocalTime safeNow = nowTime != null ? nowTime : LocalTime.now();

        LocalDate date = extractDate(normalized, safeToday);
        LocalTime[] range = extractTimeRange(normalized);
        boolean dateExplicit = date != null;
        boolean timeExplicit = range != null;

        if (range == null) {
            range = inferTimeFromPeriod(normalized);
        }
        if (date == null) {
            if (range != null && range[0].isAfter(safeNow.plusMinutes(15))) {
                date = safeToday;
            } else if (range != null) {
                date = safeToday.plusDays(1);
            } else {
                // Mặc định khung gần nhất không rơi vào quá khứ
                if (safeNow.isBefore(LocalTime.of(13, 30))) {
                    date = safeToday;
                    range = new LocalTime[]{LocalTime.of(14, 0), LocalTime.of(16, 0)};
                } else if (safeNow.isBefore(LocalTime.of(17, 30))) {
                    date = safeToday;
                    range = new LocalTime[]{LocalTime.of(18, 0), LocalTime.of(20, 0)};
                } else {
                    date = safeToday.plusDays(1);
                    range = new LocalTime[]{LocalTime.of(8, 0), LocalTime.of(10, 0)};
                }
            }
        }
        if (range == null) {
            range = new LocalTime[]{LocalTime.of(8, 0), LocalTime.of(10, 0)};
        }

        Integer minCapacity = extractCapacity(normalized);
        String equipment = extractEquipment(normalized);
        String building = extractBuilding(normalized);

        return new RoomSearchCriteria(
                date,
                range[0],
                range[1],
                minCapacity,
                equipment,
                building,
                dateExplicit,
                timeExplicit
        );
    }

    public boolean isHardBlocked(String rawQuestion) {
        String normalized = normalize(rawQuestion);
        if (normalized.isEmpty()) {
            return true;
        }
        if (PROMPT_INJECTION_PATTERN.matcher(normalized).find()) {
            return true;
        }
        boolean hasStudyAnchor = STUDY_DOMAIN_ANCHOR.matcher(normalized).find();
        return OUT_OF_SCOPE_PATTERN.matcher(normalized).find() && !hasStudyAnchor;
    }

    public boolean isGreetingOnly(String rawQuestion) {
        return GREETING_ONLY_PATTERN.matcher(normalize(rawQuestion)).matches();
    }

    public boolean isThanksOrAck(String rawQuestion) {
        String norm = normalize(rawQuestion);
        return THANKS_PATTERN.matcher(norm).matches() || SHORT_ACK_PATTERN.matcher(norm).matches();
    }

    public boolean isFarewell(String rawQuestion) {
        return FAREWELL_PATTERN.matcher(normalize(rawQuestion)).matches();
    }

    public boolean isSocialSmallTalk(String rawQuestion) {
        return isGreetingOnly(rawQuestion) || isThanksOrAck(rawQuestion) || isFarewell(rawQuestion);
    }

    /**
     * Trích xuất tham số tìm phòng từ JSON do Gemini trả về, tự động bù các trường thiếu bằng fallback rule-based.
     */
    public RoomSearchCriteria parseRoomCriteriaFromJson(String rawJson,
                                                        RoomSearchCriteria fallback) {
        if (rawJson == null || rawJson.isBlank()) {
            return fallback;
        }
        LocalDate parsedDate = parseIsoDate(extractJsonString(rawJson, "date"));
        LocalTime parsedStart = parseIsoTime(extractJsonString(rawJson, "startTime"));
        LocalTime parsedEnd = parseIsoTime(extractJsonString(rawJson, "endTime"));
        Integer parsedCap = extractJsonInt(rawJson, "minCapacity");
        String parsedEquip = extractJsonString(rawJson, "equipment");
        String parsedBuilding = extractJsonString(rawJson, "building");

        LocalDate finalDate = parsedDate != null ? parsedDate : fallback.date();
        LocalTime finalStart = fallback.startTime();
        LocalTime finalEnd = fallback.endTime();
        boolean timeValid = false;

        if (parsedStart != null && parsedEnd != null && parsedEnd.isAfter(parsedStart)) {
            finalStart = parsedStart;
            finalEnd = parsedEnd;
            timeValid = true;
        } else if (parsedStart != null && parsedStart.isBefore(LocalTime.of(21, 0))) {
            finalStart = parsedStart;
            finalEnd = parsedStart.plusHours(2);
            timeValid = true;
        }

        Integer finalCap = (parsedCap != null && parsedCap >= 1 && parsedCap <= 500)
                ? parsedCap
                : fallback.minCapacity();
        String finalEquip = (parsedEquip != null && !parsedEquip.isBlank())
                ? parsedEquip.trim()
                : fallback.equipment();
        String finalBuilding = (parsedBuilding != null && !parsedBuilding.isBlank())
                ? parsedBuilding.trim().toUpperCase(Locale.ROOT)
                : fallback.building();

        return new RoomSearchCriteria(
                finalDate,
                finalStart,
                finalEnd,
                finalCap,
                finalEquip,
                finalBuilding,
                parsedDate != null || fallback.dateExplicit(),
                timeValid || fallback.timeExplicit()
        );
    }

    private LocalDate parseIsoDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (Exception ex) {
            return null;
        }
    }

    private LocalTime parseIsoTime(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        try {
            if (trimmed.matches("\\d{1,2}:\\d{2}")) {
                String[] parts = trimmed.split(":");
                int h = Integer.parseInt(parts[0]);
                int m = Integer.parseInt(parts[1]);
                if (isValidClock(h, m)) {
                    return LocalTime.of(h, m);
                }
            }
            return LocalTime.parse(trimmed);
        } catch (Exception ex) {
            return null;
        }
    }

    private String extractJsonString(String json, String field) {
        Matcher matcher = Pattern.compile(
                String.format(JSON_STRING_FIELD.pattern(), Pattern.quote(field)),
                Pattern.CASE_INSENSITIVE
        ).matcher(json);
        return matcher.find() ? matcher.group(1) : null;
    }

    private Integer extractJsonInt(String json, String field) {
        Matcher matcher = Pattern.compile(
                String.format(JSON_INT_FIELD.pattern(), Pattern.quote(field)),
                Pattern.CASE_INSENSITIVE
        ).matcher(json);
        if (!matcher.find()) {
            return null;
        }
        try {
            return Integer.parseInt(matcher.group(1));
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    public String normalize(String input) {
        if (input == null) {
            return "";
        }
        String nfd = Normalizer.normalize(input, Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();
    }

    private LocalDate extractDate(String normalized, LocalDate today) {
        Matcher isoMatcher = DATE_ISO_PATTERN.matcher(normalized);
        if (isoMatcher.find()) {
            try {
                return LocalDate.of(
                        Integer.parseInt(isoMatcher.group(1)),
                        Integer.parseInt(isoMatcher.group(2)),
                        Integer.parseInt(isoMatcher.group(3))
                );
            } catch (Exception ignored) {
                // Bỏ qua ngày không hợp lệ
            }
        }

        Matcher dmyMatcher = DATE_DMY_PATTERN.matcher(normalized);
        if (dmyMatcher.find()) {
            try {
                int day = Integer.parseInt(dmyMatcher.group(1));
                int month = Integer.parseInt(dmyMatcher.group(2));
                int year = today.getYear();
                if (dmyMatcher.group(3) != null) {
                    int rawYear = Integer.parseInt(dmyMatcher.group(3));
                    year = rawYear < 100 ? 2000 + rawYear : rawYear;
                }
                return LocalDate.of(year, month, day);
            } catch (Exception ignored) {
                // Bỏ qua ngày không hợp lệ
            }
        }

        if (normalized.contains("hom nay") || normalized.contains("chieu nay")
                || normalized.contains("sang nay") || normalized.contains("toi nay")) {
            return today;
        }
        if (normalized.contains("ngay mai") || normalized.contains("chieu mai")
                || normalized.contains("sang mai") || normalized.contains("toi mai")
                || normalized.matches(".*\\bmai\\b.*")) {
            return today.plusDays(1);
        }
        if (normalized.contains("ngay kia") || normalized.contains("ngay mot")) {
            return today.plusDays(2);
        }

        DayOfWeek targetDay = detectDayOfWeek(normalized);
        if (targetDay != null) {
            int diff = targetDay.getValue() - today.getDayOfWeek().getValue();
            if (diff < 0) {
                diff += 7;
            }
            return today.plusDays(diff);
        }
        return null;
    }

    private DayOfWeek detectDayOfWeek(String normalized) {
        if (normalized.matches(".*\\b(thu 2|t2|thu hai)\\b.*")) return DayOfWeek.MONDAY;
        if (normalized.matches(".*\\b(thu 3|t3|thu ba)\\b.*")) return DayOfWeek.TUESDAY;
        if (normalized.matches(".*\\b(thu 4|t4|thu tu)\\b.*")) return DayOfWeek.WEDNESDAY;
        if (normalized.matches(".*\\b(thu 5|t5|thu nam)\\b.*")) return DayOfWeek.THURSDAY;
        if (normalized.matches(".*\\b(thu 6|t6|thu sau)\\b.*")) return DayOfWeek.FRIDAY;
        if (normalized.matches(".*\\b(thu 7|t7|thu bay)\\b.*")) return DayOfWeek.SATURDAY;
        if (normalized.matches(".*\\b(chu nhat|cn)\\b.*")) return DayOfWeek.SUNDAY;
        return null;
    }

    private LocalTime[] extractTimeRange(String normalized) {
        Matcher rangeMatcher = TIME_RANGE_PATTERN.matcher(normalized);
        if (rangeMatcher.find()) {
            int sh = Integer.parseInt(rangeMatcher.group(1));
            int sm = rangeMatcher.group(2) != null ? Integer.parseInt(rangeMatcher.group(2)) : 0;
            int eh = Integer.parseInt(rangeMatcher.group(3));
            int em = rangeMatcher.group(4) != null ? Integer.parseInt(rangeMatcher.group(4)) : 0;

            // Tự suy buổi chiều nếu người dùng viết "chiều 2h-4h"
            if (normalized.contains("chieu") && sh >= 1 && sh <= 6) {
                sh += 12;
                if (eh >= 1 && eh <= 8) {
                    eh += 12;
                }
            } else if (normalized.contains("toi") && sh >= 6 && sh <= 10) {
                sh += 12;
                if (eh >= 7 && eh <= 11) {
                    eh += 12;
                }
            }

            if (isValidClock(sh, sm) && isValidClock(eh, em)) {
                LocalTime start = LocalTime.of(sh, sm);
                LocalTime end = LocalTime.of(eh, em);
                if (end.isAfter(start)) {
                    return new LocalTime[]{start, end};
                }
            }
        }

        Matcher singleMatcher = SINGLE_TIME_PATTERN.matcher(normalized);
        if (singleMatcher.find()) {
            int sh = Integer.parseInt(singleMatcher.group(1));
            int sm = singleMatcher.group(2) != null ? Integer.parseInt(singleMatcher.group(2)) : 0;
            if (normalized.contains("chieu") && sh >= 1 && sh <= 6) {
                sh += 12;
            } else if (normalized.contains("toi") && sh >= 6 && sh <= 10) {
                sh += 12;
            }
            if (isValidClock(sh, sm) && sh <= 21) {
                LocalTime start = LocalTime.of(sh, sm);
                LocalTime end = start.plusHours(2);
                if (end.isAfter(start)) {
                    return new LocalTime[]{start, end};
                }
            }
        }
        return null;
    }

    private LocalTime[] inferTimeFromPeriod(String normalized) {
        if (normalized.contains("sang")) {
            return new LocalTime[]{LocalTime.of(8, 0), LocalTime.of(10, 0)};
        }
        if (normalized.contains("trua")) {
            return new LocalTime[]{LocalTime.of(11, 30), LocalTime.of(13, 30)};
        }
        if (normalized.contains("chieu")) {
            return new LocalTime[]{LocalTime.of(14, 0), LocalTime.of(16, 0)};
        }
        if (normalized.contains("toi")) {
            return new LocalTime[]{LocalTime.of(18, 0), LocalTime.of(20, 0)};
        }
        return null;
    }

    private Integer extractCapacity(String normalized) {
        Matcher matcher = CAPACITY_PATTERN.matcher(normalized);
        if (matcher.find()) {
            try {
                int cap = Integer.parseInt(matcher.group(1));
                if (cap >= 1 && cap <= 500) {
                    return cap;
                }
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String extractEquipment(String normalized) {
        Set<String> found = new LinkedHashSet<>();
        for (EquipmentKeyword kw : EQUIPMENT_KEYWORDS) {
            if (normalized.contains(kw.keyword())) {
                found.add(kw.label());
            }
        }
        return found.isEmpty() ? "" : String.join(", ", found);
    }

    private String extractBuilding(String normalized) {
        Matcher matcher = BUILDING_PATTERN.matcher(normalized);
        if (matcher.find()) {
            return matcher.group(1).toUpperCase(Locale.ROOT);
        }
        return "";
    }

    private boolean isValidClock(int hour, int minute) {
        return hour >= 0 && hour <= 23 && minute >= 0 && minute <= 59;
    }

    private boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) {
                return true;
            }
        }
        return false;
    }

    private record EquipmentKeyword(String keyword, String label) {
    }

    public record RoomSearchCriteria(
            LocalDate date,
            LocalTime startTime,
            LocalTime endTime,
            Integer minCapacity,
            String equipment,
            String building,
            boolean dateExplicit,
            boolean timeExplicit
    ) {
        public List<String> equipmentTokens() {
            if (equipment == null || equipment.isBlank()) {
                return List.of();
            }
            List<String> tokens = new ArrayList<>();
            for (String token : equipment.split("[,;]")) {
                String trimmed = token.trim();
                if (!trimmed.isEmpty()) {
                    tokens.add(trimmed);
                }
            }
            return tokens;
        }
    }
}
