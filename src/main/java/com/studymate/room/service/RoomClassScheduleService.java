package com.studymate.room.service;

import com.studymate.room.dto.RoomClassScheduleDto;
import com.studymate.room.dto.ScheduleImportResultDto;
import com.studymate.room.entity.Room;
import com.studymate.room.entity.RoomClassSchedule;
import com.studymate.room.repository.RoomClassScheduleRepository;
import com.studymate.room.repository.RoomRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class RoomClassScheduleService {

    private static final int MAX_ERROR_MESSAGES = 20;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("H:mm");

    private final RoomClassScheduleRepository scheduleRepository;
    private final RoomRepository roomRepository;
    private final RoomImportService roomImportService;

    public RoomClassScheduleService(RoomClassScheduleRepository scheduleRepository,
                                    RoomRepository roomRepository,
                                    RoomImportService roomImportService) {
        this.scheduleRepository = scheduleRepository;
        this.roomRepository = roomRepository;
        this.roomImportService = roomImportService;
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional(readOnly = true)
    public Page<RoomClassScheduleDto> search(String keyword, Pageable pageable) {
        String normalized = (keyword == null || keyword.isBlank()) ? null : keyword.trim();
        return scheduleRepository.search(normalized, pageable);
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public ScheduleImportResultDto importCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Vui lòng chọn file CSV không rỗng.");
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            return importFromReader(reader);
        } catch (IOException ex) {
            throw new IllegalArgumentException("Không thể đọc nội dung file CSV.", ex);
        }
    }

    public byte[] generateSampleCsv() {
        String content = "\uFEFF"
                + "room_name,day_of_week,start_time,end_time,subject,start_date,end_date\r\n"
                + "A1-101,2,07:00,09:30,Lập trình hướng đối tượng,2026-09-07,2027-01-10\r\n"
                + "A1-101,4,13:30,16:00,Cơ sở dữ liệu,2026-09-07,2027-01-10\r\n";
        return content.getBytes(StandardCharsets.UTF_8);
    }

    // Thay thế toàn bộ lịch cũ. Có bất kỳ dòng lỗi nào thì không áp dụng gì cả.
    ScheduleImportResultDto importFromReader(BufferedReader reader) throws IOException {
        Map<String, Room> rooms = new HashMap<>();
        for (Room r : roomRepository.findAll()) {
            rooms.put(r.getCode().trim().toUpperCase(Locale.ROOT), r);
        }

        List<RoomClassSchedule> parsed = new ArrayList<>();
        List<String> errors = new ArrayList<>();
        int errorCount = 0;
        int totalRows = 0;
        char delimiter = ',';
        boolean firstNonEmptySeen = false;
        int lineNumber = 0;
        String rawLine;

        while ((rawLine = reader.readLine()) != null) {
            lineNumber++;
            if (lineNumber == 1 && rawLine.startsWith("\uFEFF")) {
                rawLine = rawLine.substring(1);
            }
            if (rawLine.isBlank()) {
                continue;
            }
            if (!firstNonEmptySeen) {
                firstNonEmptySeen = true;
                delimiter = (rawLine.contains(";") && !rawLine.contains(",")) ? ';' : ',';
                List<String> header = roomImportService.parseCsvLine(rawLine, delimiter);
                if (!header.isEmpty() && "room_name".equalsIgnoreCase(header.get(0).trim())) {
                    continue;
                }
            }

            totalRows++;
            String error = null;
            RoomClassSchedule schedule = null;
            List<String> cols = roomImportService.parseCsvLine(rawLine, delimiter);
            if (cols.size() < 7) {
                error = "thiếu cột (cần room_name,day_of_week,start_time,end_time,subject,start_date,end_date)";
            } else {
                try {
                    schedule = parseRow(cols, rooms);
                } catch (IllegalArgumentException | DateTimeParseException ex) {
                    error = ex instanceof DateTimeParseException
                            ? "giờ hoặc ngày sai định dạng (giờ HH:mm, ngày yyyy-MM-dd)"
                            : ex.getMessage();
                }
            }
            if (error != null) {
                errorCount++;
                if (errors.size() < MAX_ERROR_MESSAGES) {
                    errors.add("Dòng " + lineNumber + ": " + error + ".");
                }
            } else {
                parsed.add(schedule);
            }
        }

        if (errorCount == 0 && parsed.isEmpty()) {
            errors.add("File không có dòng dữ liệu nào.");
            errorCount++;
        }
        if (errorCount > 0) {
            return new ScheduleImportResultDto(totalRows, 0, false, errors);
        }

        scheduleRepository.deleteAllInBatch();
        scheduleRepository.saveAll(parsed);
        return new ScheduleImportResultDto(totalRows, parsed.size(), true, errors);
    }

    private RoomClassSchedule parseRow(List<String> cols, Map<String, Room> rooms) {
        String roomName = cols.get(0).trim().toUpperCase(Locale.ROOT);
        Room room = rooms.get(roomName);
        if (room == null) {
            throw new IllegalArgumentException("không tìm thấy phòng \"" + cols.get(0).trim() + "\"");
        }

        int csvDay;
        try {
            csvDay = Integer.parseInt(cols.get(1).trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("day_of_week phải là số từ 2 đến 8");
        }
        if (csvDay < 2 || csvDay > 8) {
            throw new IllegalArgumentException("day_of_week phải từ 2 (Thứ hai) đến 8 (Chủ nhật)");
        }
        int isoDay = csvDay == 8 ? 7 : csvDay - 1;

        LocalTime start = LocalTime.parse(cols.get(2).trim(), TIME);
        LocalTime end = LocalTime.parse(cols.get(3).trim(), TIME);
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("giờ kết thúc phải sau giờ bắt đầu");
        }

        String subject = cols.get(4).trim();
        if (subject.isEmpty() || subject.length() > 150) {
            throw new IllegalArgumentException("subject không được trống và tối đa 150 ký tự");
        }

        LocalDate startDate = LocalDate.parse(cols.get(5).trim());
        LocalDate endDate = LocalDate.parse(cols.get(6).trim());
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("end_date phải sau hoặc bằng start_date");
        }

        RoomClassSchedule s = new RoomClassSchedule();
        s.setRoom(room);
        s.setDayOfWeek(isoDay);
        s.setStartTime(start);
        s.setEndTime(end);
        s.setSubject(subject);
        s.setStartDate(startDate);
        s.setEndDate(endDate);
        s.setCreatedAt(LocalDateTime.now());
        return s;
    }
}