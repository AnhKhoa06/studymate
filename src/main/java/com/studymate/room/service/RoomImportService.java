package com.studymate.room.service;

import com.studymate.room.dto.RoomImportResultDto;
import com.studymate.room.entity.Room;
import com.studymate.room.entity.RoomStatus;
import com.studymate.room.repository.RoomRepository;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class RoomImportService {

    private static final int MAX_ERROR_MESSAGES = 20;
    private static final int MAX_BUILDING_LENGTH = 50;
    private static final int MAX_NAME_LENGTH = 30;
    private static final int MAX_EQUIPMENT_LENGTH = 255;
    private static final int MAX_CAPACITY = 500;

    private final RoomRepository roomRepository;

    public RoomImportService(RoomRepository roomRepository) {
        this.roomRepository = roomRepository;
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public RoomImportResultDto importCsv(MultipartFile file) {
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
                + "building_name,room_name,capacity,equipment,status\r\n"
                + "A1,A1-101,12,\"Máy chiếu, bảng trắng\",AVAILABLE\r\n"
                + "A1,A1-102,8,Bảng trắng,AVAILABLE\r\n"
                + "B1,B1-201,20,\"Máy chiếu, TV, ổ cắm\",MAINTENANCE\r\n";
        return content.getBytes(StandardCharsets.UTF_8);
    }

    // Upsert theo tên phòng (room_name). Phòng không có trong file được giữ nguyên vì có thể đã có lịch đặt.
    RoomImportResultDto importFromReader(BufferedReader reader) throws IOException {
        Map<String, Room> roomsByName = new HashMap<>();
        for (Room r : roomRepository.findAll()) {
            roomsByName.put(normalizeName(r.getCode()), r);
        }

        int totalRows = 0;
        int added = 0;
        int updated = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<>();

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
                delimiter = detectDelimiter(rawLine);
                List<String> headerCols = parseCsvLine(rawLine, delimiter);
                if (!headerCols.isEmpty() && isHeaderColumn(headerCols.get(0))) {
                    continue;
                }
            }

            totalRows++;
            List<String> cols = parseCsvLine(rawLine, delimiter);
            if (cols.size() < 3) {
                skipped++;
                addError(errors, "Dòng " + lineNumber + ": thiếu cột (cần building_name, room_name, capacity).");
                continue;
            }

            String building = cols.get(0).trim();
            String roomName = cols.get(1).trim();
            String capacityText = cols.get(2).trim();
            String equipment = cols.size() > 3 ? cols.get(3).trim() : "";
            String statusText = cols.size() > 4 ? cols.get(4).trim() : "";

            if (building.isEmpty() || roomName.isEmpty()) {
                skipped++;
                addError(errors, "Dòng " + lineNumber + ": tòa nhà hoặc tên phòng bị bỏ trống.");
                continue;
            }
            if (building.length() > MAX_BUILDING_LENGTH
                    || roomName.length() > MAX_NAME_LENGTH
                    || equipment.length() > MAX_EQUIPMENT_LENGTH) {
                skipped++;
                addError(errors, "Dòng " + lineNumber + ": dữ liệu vượt quá độ dài cho phép.");
                continue;
            }

            int capacity;
            try {
                capacity = Integer.parseInt(capacityText);
            } catch (NumberFormatException ex) {
                skipped++;
                addError(errors, "Dòng " + lineNumber + ": sức chứa phải là số nguyên.");
                continue;
            }
            if (capacity < 1 || capacity > MAX_CAPACITY) {
                skipped++;
                addError(errors, "Dòng " + lineNumber + ": sức chứa phải từ 1 đến " + MAX_CAPACITY + ".");
                continue;
            }

            // Để trống status: phòng mới = AVAILABLE, phòng đã có = giữ nguyên trạng thái hiện tại
            RoomStatus status = null;
            if (!statusText.isEmpty()) {
                try {
                    status = RoomStatus.valueOf(statusText.toUpperCase(Locale.ROOT));
                } catch (IllegalArgumentException ex) {
                    skipped++;
                    addError(errors, "Dòng " + lineNumber + ": trạng thái không hợp lệ (AVAILABLE, MAINTENANCE hoặc INACTIVE).");
                    continue;
                }
            }

            String key = normalizeName(roomName);
            Room existing = roomsByName.get(key);
            LocalDateTime now = LocalDateTime.now();

            if (existing == null) {
                Room room = new Room();
                room.setCode(key);
                room.setBuilding(building);
                room.setCapacity(capacity);
                room.setEquipment(equipment);
                room.setStatus(status != null ? status : RoomStatus.AVAILABLE);
                room.setCreatedAt(now);
                room.setUpdatedAt(now);
                roomsByName.put(key, roomRepository.save(room));
                added++;
            } else {
                boolean changed = !existing.getBuilding().equals(building)
                        || existing.getCapacity() != capacity
                        || !existing.getEquipment().equals(equipment)
                        || (status != null && existing.getStatus() != status);
                if (changed) {
                    existing.setBuilding(building);
                    existing.setCapacity(capacity);
                    existing.setEquipment(equipment);
                    if (status != null) {
                        existing.setStatus(status);
                    }
                    existing.setUpdatedAt(now);
                    roomRepository.save(existing);
                    updated++;
                } else {
                    skipped++;
                }
            }
        }

        return new RoomImportResultDto(totalRows, added, updated, skipped, errors);
    }

    private char detectDelimiter(String line) {
        return line.contains(";") && !line.contains(",") ? ';' : ',';
    }

    private boolean isHeaderColumn(String firstCell) {
        String normalized = firstCell.trim().toLowerCase(Locale.ROOT);
        return "building_name".equals(normalized) || "building".equals(normalized) || "tòa nhà".equals(normalized);
    }

    // Hỗ trợ dấu ngoặc kép RFC-4180 để thiết bị có dấu phẩy không bị tách nhầm cột
    List<String> parseCsvLine(String line, char delimiter) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;

        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == delimiter && !inQuotes) {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        cells.add(current.toString());
        return cells;
    }

    private void addError(List<String> errors, String message) {
        if (errors.size() < MAX_ERROR_MESSAGES) {
            errors.add(message);
        }
    }

    private String normalizeName(String value) {
        return value.trim().toUpperCase(Locale.ROOT);
    }
}