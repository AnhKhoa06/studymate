package com.studymate.insight.service;

import com.studymate.insight.dto.CommonTimeWindowDto;

import java.time.LocalDate;
import java.util.List;

/**
 * Interface mỏng bọc dịch vụ tìm giờ rảnh chung của nhóm (module matching của Khương).
 * Khi CommonAvailabilityService được merge, chỉ cần thay hoặc bổ sung lớp cài đặt interface này.
 */
public interface GroupCommonAvailabilityProvider {

    List<CommonTimeWindowDto> findCommonWindows(List<Long> memberUserIds, LocalDate date);
}
