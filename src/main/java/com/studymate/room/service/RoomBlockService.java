package com.studymate.room.service;

import com.studymate.room.dto.RoomBlockDto;
import com.studymate.room.dto.RoomBlockFormRequest;
import com.studymate.room.entity.BookingStatus;
import com.studymate.room.entity.Room;
import com.studymate.room.entity.RoomBlock;
import com.studymate.room.repository.BookingRepository;
import com.studymate.room.repository.RoomBlockRepository;
import com.studymate.room.repository.RoomRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class RoomBlockService {

    private final RoomBlockRepository blockRepository;
    private final RoomRepository roomRepository;
    private final BookingRepository bookingRepository;

    public RoomBlockService(RoomBlockRepository blockRepository,
                            RoomRepository roomRepository,
                            BookingRepository bookingRepository) {
        this.blockRepository = blockRepository;
        this.roomRepository = roomRepository;
        this.bookingRepository = bookingRepository;
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional(readOnly = true)
    public Page<RoomBlockDto> listUpcoming(Pageable pageable) {
        return blockRepository.findUpcoming(LocalDateTime.now(), pageable);
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public RoomBlockDto createBlock(Long managerUserId, RoomBlockFormRequest request) {
        LocalDateTime start = request.getStartTime();
        LocalDateTime end = request.getEndTime();
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Thời gian kết thúc phải sau thời gian bắt đầu");
        }
        if (!end.isAfter(LocalDateTime.now())) {
            throw new IllegalArgumentException("Khung giờ khóa phải nằm trong tương lai");
        }

        // Khóa dòng phòng để tuần tự với luồng đặt phòng của sinh viên
        Room room = roomRepository.findByIdForUpdate(request.getRoomId())
                .orElseThrow(() -> new RoomService.RoomNotFoundException("Không tìm thấy phòng học"));

        if (bookingRepository.existsOverlappingBooking(room.getId(), start, end, BookingStatus.ACTIVE_STATUSES)) {
            throw new IllegalStateException("Khung giờ này đã có nhóm đặt (chờ duyệt hoặc đã duyệt). "
                    + "Hãy từ chối hoặc yêu cầu nhóm hủy đơn trước khi khóa phòng.");
        }

        RoomBlock block = new RoomBlock();
        block.setRoom(room);
        block.setStartTime(start);
        block.setEndTime(end);
        block.setReason(request.getReason().trim());
        block.setCreatedByUserId(managerUserId);
        block.setCreatedAt(LocalDateTime.now());
        RoomBlock saved = blockRepository.save(block);

        return new RoomBlockDto(saved.getId(), room.getId(), room.getCode(), room.getBuilding(),
                saved.getStartTime(), saved.getEndTime(), saved.getReason(), saved.getCreatedAt());
    }

    @PreAuthorize("hasRole('MANAGER')")
    @Transactional
    public void deleteBlock(Long blockId) {
        if (!blockRepository.existsById(blockId)) {
            throw new IllegalArgumentException("Không tìm thấy khung giờ khóa");
        }
        blockRepository.deleteById(blockId);
    }
}