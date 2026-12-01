package com.studymate.insight.service;

import com.studymate.group.service.GroupService;
import com.studymate.insight.dto.RecipientContactDto;
import com.studymate.insight.dto.UpcomingBookingReminderDto;
import com.studymate.insight.entity.ReminderLog;
import com.studymate.insight.entity.ReminderStatus;
import com.studymate.insight.entity.ReminderType;
import com.studymate.insight.event.ReminderSentEvent;
import com.studymate.insight.repository.ReminderLogRepository;
import com.studymate.insight.repository.ReminderQueryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

@Service
public class ReminderService {

    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);
    private static final DateTimeFormatter TIME_FORMATTER = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy");
    private static final DateTimeFormatter HOUR_FORMATTER = DateTimeFormatter.ofPattern("HH:mm");
    private static final long REMINDER_LEAD_MINUTES = 60L;

    private final ReminderQueryRepository reminderQueryRepository;
    private final ReminderLogRepository reminderLogRepository;
    private final GroupService groupService;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;
    private final String mailFrom;

    public ReminderService(
            ReminderQueryRepository reminderQueryRepository,
            ReminderLogRepository reminderLogRepository,
            GroupService groupService,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            ApplicationEventPublisher eventPublisher,
            TransactionTemplate transactionTemplate,
            @Value("${spring.mail.from:no-reply@studymate.local}") String mailFrom) {
        this.reminderQueryRepository = reminderQueryRepository;
        this.reminderLogRepository = reminderLogRepository;
        this.groupService = groupService;
        this.mailSenderProvider = mailSenderProvider;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = transactionTemplate;
        this.mailFrom = mailFrom;
    }

    @Scheduled(
            initialDelayString = "${insight.reminder.initial-delay-ms:60000}",
            fixedDelayString = "${insight.reminder.poll-ms:300000}"
    )
    public int sendUpcomingBookingReminders() {
        return sendUpcomingBookingReminders(LocalDateTime.now());
    }

    public int sendUpcomingBookingReminders(LocalDateTime referenceNow) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null) {
            log.warn("Chua cau hinh JavaMailSender; bo qua luot nhac lich dat phong");
            return 0;
        }

        LocalDateTime windowEnd = referenceNow.plusMinutes(REMINDER_LEAD_MINUTES);
        List<UpcomingBookingReminderDto> upcomingBookings =
                reminderQueryRepository.findUpcomingApprovedBookings(referenceNow, windowEnd);

        int sentCount = 0;
        for (UpcomingBookingReminderDto booking : upcomingBookings) {
            sentCount += processBookingReminders(mailSender, booking, referenceNow);
        }
        return sentCount;
    }

    private int processBookingReminders(
            JavaMailSender mailSender,
            UpcomingBookingReminderDto booking,
            LocalDateTime sentAt) {
        List<Long> memberIds;
        try {
            memberIds = groupService.getMemberUserIds(booking.groupId());
        } catch (RuntimeException ex) {
            log.warn("Khong lay duoc danh sach thanh vien cho bookingId={}: {}", booking.bookingId(), ex.getMessage());
            return 0;
        }
        if (memberIds == null || memberIds.isEmpty()) {
            return 0;
        }

        Map<Long, RecipientContactDto> contacts = reminderQueryRepository.findEnabledContactsByUserIds(memberIds);
        int sentForBooking = 0;
        for (Long memberId : memberIds) {
            RecipientContactDto contact = contacts.get(memberId);
            if (contact == null || contact.email() == null || contact.email().isBlank()) {
                continue;
            }
            if (sendIfNotReminded(mailSender, booking, contact, sentAt)) {
                sentForBooking++;
            }
        }
        return sentForBooking;
    }

    private boolean sendIfNotReminded(
            JavaMailSender mailSender,
            UpcomingBookingReminderDto booking,
            RecipientContactDto contact,
            LocalDateTime sentAt) {
        if (reminderLogRepository.existsByBookingIdAndRecipientUserIdAndReminderTypeAndTargetStartTime(
                booking.bookingId(), contact.userId(), ReminderType.BOOKING_UPCOMING, booking.startTime())) {
            return false;
        }

        try {
            Boolean sent = transactionTemplate.execute(status -> {
                if (reminderLogRepository.existsByBookingIdAndRecipientUserIdAndReminderTypeAndTargetStartTime(
                        booking.bookingId(), contact.userId(), ReminderType.BOOKING_UPCOMING, booking.startTime())) {
                    return Boolean.FALSE;
                }

                ReminderLog entry = new ReminderLog();
                entry.setBookingId(booking.bookingId());
                entry.setRecipientUserId(contact.userId());
                entry.setReminderType(ReminderType.BOOKING_UPCOMING);
                entry.setTargetStartTime(booking.startTime());
                entry.setSentAt(sentAt);
                entry.setStatus(ReminderStatus.SENT);
                reminderLogRepository.saveAndFlush(entry);

                mailSender.send(buildReminderMessage(booking, contact));
                return Boolean.TRUE;
            });

            if (Boolean.TRUE.equals(sent)) {
                eventPublisher.publishEvent(new ReminderSentEvent(
                        booking.bookingId(),
                        booking.groupId(),
                        contact.userId(),
                        booking.roomCode(),
                        booking.startTime(),
                        sentAt
                ));
                return true;
            }
        } catch (DataIntegrityViolationException ex) {
            // Ban ghi chong trung da ton tai tu luong khac
            return false;
        } catch (RuntimeException ex) {
            log.warn("Gui nhac lich that bai cho bookingId={}, userId={}: {}",
                    booking.bookingId(), contact.userId(), ex.getMessage());
        }
        return false;
    }

    private SimpleMailMessage buildReminderMessage(UpcomingBookingReminderDto booking, RecipientContactDto contact) {
        String recipientName = (contact.fullName() != null && !contact.fullName().isBlank())
                ? contact.fullName()
                : "bạn";
        String purposeLine = (booking.purpose() != null && !booking.purpose().isBlank())
                ? "\nMục đích: " + booking.purpose()
                : "";

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(contact.email());
        message.setSubject("[StudyMate] Nhắc lịch học nhóm tại phòng " + booking.roomCode());
        message.setText("Xin chào " + recipientName + ",\n\n"
                + "Nhóm " + booking.groupName() + " có lịch học sắp diễn ra:\n"
                + "- Phòng học: " + booking.roomCode() + " (Tòa " + booking.building() + ")\n"
                + "- Thời gian: " + booking.startTime().format(TIME_FORMATTER)
                + " - " + booking.endTime().format(HOUR_FORMATTER)
                + purposeLine
                + "\n\nVui lòng có mặt đúng giờ để buổi học diễn ra thuận lợi.");
        return message;
    }
}
