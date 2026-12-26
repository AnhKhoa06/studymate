# StudyMate: Phân công công việc và kế hoạch triển khai

Nhóm: Khoa, Khương, Huy, Lịch, Khang. Repo: github.com/AnhKhoa06/studymate. Tài liệu này đi kèm file AGENTS.md trong repo (quy ước code cho cả nhóm và cho agent).
Tên lớp trong tài liệu chỉ là gợi ý, không bắt buộc.

## 1. Thiết lập ban đầu (mỗi người làm trước khi code)

1. Chấp nhận lời mời vào repo GitHub (kiểm tra email).
2. Cài JDK 21, Git, MySQL 8 và MySQL Workbench, VS Code (kèm Extension Pack for Java và Spring Boot Extension Pack).
3. Clone repo vào thư mục C:\\PTPMHDT bằng lệnh `git clone https://github.com/AnhKhoa06/studymate.git`.
4. Tạo cơ sở dữ liệu trên máy mình: `CREATE DATABASE studymate_oop CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`
5. Tạo file `src/main/resources/application-local.properties` (file này đã nằm trong .gitignore, tuyệt đối không commit) và ghi mật khẩu MySQL của máy mình vào đó.
6. Chạy thử: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"`, mở http://localhost:8080. Thấy trang đăng nhập của Spring Security là khung đã chạy đúng.
7. Cài extension agent (Antigravity hoặc Copilot), mở đúng thư mục studymate để agent đọc AGENTS.md. Tắt tính năng tự chấp nhận thay đổi và đặt quyền ở mức hỏi trước khi chạy lệnh.

## 2. Quy ước chung cần thống nhất

| Mục                    | Quy ước                                                                                                                                                                                                                                          |
| ---------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Tên CSDL               | `studymate_oop` trên máy của mỗi người                                                                                                                                                                                                           |
| Nhánh                  | `feature/<module>-<mo-ta>`, mỗi việc nhỏ một nhánh, merge sớm                                                                                                                                                                                    |
| Commit                 | `feat(module): ...`, `fix(module): ...`, `test: ...`, `docs: ...`                                                                                                                                                                                |
| Migration Flyway       | `V<yyyyMMddHHmm>__mo_ta.sql`, mỗi người chỉ tạo bảng của module mình, không sửa file đã merge                                                                                                                                                    |
| Tham chiếu giữa module | Dùng id (userId, groupId, roomId) thay cho quan hệ JPA chéo module; module chỉ gọi Service của module khác, không dùng Repository của module khác                                                                                                |
| Role                   | `STUDENT`, `MANAGER`, `ADMIN`                                                                                                                                                                                                                    |
| Đường dẫn              | user: `/login`, `/register`, `/profile`, `/admin/users`, `/assistant`; matching: `/matching`; group: `/groups`; chat: `/chat`, `/notifications`, `/ws`; room: `/rooms`, `/bookings`, `/manager/rooms`; insight: `/insight`, `/manager/dashboard` |
| File dùng chung        | `pom.xml`, `SecurityConfig`, `application.properties`, layout chung: chỉ Khoa sửa, người khác cần gì thì nhờ Khoa hoặc tạo PR nhỏ riêng                                                                                                          |
| Mỗi người              | Viết test cho module mình và phải giải thích được mọi dòng code trong module (kể cả code do AI sinh ra)                                                                                                                                          |

## 3. Các giai đoạn

| Giai đoạn          | Mục tiêu                                                                                                                                                                        | Ai làm                           |
| ------------------ | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | -------------------------------- |
| 0. Nền tảng        | Khoa merge sớm nhất: User, Role, bảng users, SecurityConfig, layout chung, xử lý lỗi chung. Mọi người thiết lập máy, vẽ ERD và giao diện tĩnh cho module của mình trong lúc chờ | Khoa làm, 4 bạn còn lại chuẩn bị |
| 1. Lõi và nâng cao từng module | Entity, migration, CRUD, logic chính và các chức năng nâng cao của từng module (làm song song luôn, không cần đợi xong hết mức cơ bản). Huy merge bảng `study_groups` sớm vì Lịch cần | Tất cả, song song                |
| 2. Tích hợp                    | Matching với nhóm và AI giải thích, nhóm với AI tóm tắt chat, nhóm với đặt phòng, gợi ý phòng, gửi thông báo qua event                                                            | Tất cả, phối hợp                 |
| 3. Hoàn thiện                  | Hoàn thiện chat và thông báo realtime, rà soát bảo mật, tối ưu truy vấn, kiểm thử, báo cáo và demo                                                                               | Tất cả                           |

Các bạn khác chỉ cần clone và tạo nhánh từ `main` sau khi Khoa merge xong phần nền tảng của giai đoạn 0.

## 4. Phân công chi tiết

### 4.1 Khoa: Nền tảng, Bảo mật, Tài khoản, Hồ sơ và Trợ lý AI

- **Sở hữu:** package `user`, `common` (và phần Trợ lý AI `/assistant`); bảng `users`, `student_profiles`, `profile_subjects`, `availability_slots`, `ai_requests` (nếu cần); các file dùng chung.
- **Giai đoạn 0 (làm đầu tiên):** entity `User` (email duy nhất, passwordHash, fullName, role, enabled), enum `Role`, migration tạo `users`, `SecurityConfig` (form login, BCrypt, mặc định chặn mọi request, chỉ mở trang đăng nhập, đăng ký và tài nguyên tĩnh), layout Thymeleaf chung với menu theo role, `@ControllerAdvice` xử lý lỗi, lớp tiện ích lấy người dùng hiện tại.
- **Công việc chi tiết (làm luôn):**
  - Tài khoản, hồ sơ và phân quyền: đăng ký, đăng nhập, đăng xuất có validation; hồ sơ học tập (khoa, lớp, trình độ, mục tiêu, môn đang học, giờ rảnh theo tuần); trang ADMIN quản lý tài khoản (phân trang, tìm kiếm, khóa hoặc mở khóa, đổi role); dữ liệu mẫu cho ADMIN, MANAGER và vài STUDENT (chỉ ở profile local).
  - Bảo mật và quản trị mở rộng: khóa tạm khi đăng nhập sai nhiều lần, nhật ký hoạt động (ADMIN xem nhật ký hệ thống), quên mật khẩu qua email.
  - Trợ lý AI (LLM - chuyển từ Khang sang Khoa): gọi API LLM để giải thích vì sao hai bạn hợp nhau (cung cấp service cho Khương) và tóm tắt chat nhóm thành checklist buổi học (cung cấp service cho Huy). API key để trong biến môi trường, có xử lý lỗi và hết thời gian chờ, có phương án dự phòng (fallback) khi API không dùng được, giới hạn tần suất gọi.
- **Hoàn thành khi:** chưa đăng nhập không vào được trang nào ngoài trang công khai; sai role bị 403; mật khẩu trong CSDL là chuỗi BCrypt; có test MockMvc cho phân quyền; AI lỗi không làm hỏng trang.
- **Câu hỏi thầy có thể hỏi:** vì sao dùng BCrypt thay vì MD5 hoặc SHA; CSRF và session hoạt động thế nào; khác nhau giữa phân quyền theo URL và `@PreAuthorize`.

### 4.2 Khương: Hồ sơ gợi ý và Matching

- **Sở hữu:** package `matching`; bảng `match_feedback`. Đọc dữ liệu hồ sơ từ module của Khoa qua Service.
- **Công việc chi tiết (làm luôn):**
  - Trang tìm bạn học có lọc theo môn và khoa, danh sách phân trang kèm match score (0-100).
  - Interface `MatchCriterion` (Strategy) cùng các lớp tiêu chí: môn học chung, giờ rảnh chung, mục tiêu, trình độ; `MatchService` cộng điểm có trọng số và trả `MatchResultDto` kèm chi tiết từng tiêu chí.
  - `CommonAvailabilityService`: nhận danh sách người dùng, trả các khung giờ chung dài nhất (dùng cho nhóm).
  - Dùng truy vấn JPA để lọc ứng viên trước rồi mới tính điểm, không tải cả bảng.
  - Phản hồi và giải thích AI: bảng `match_feedback` để người dùng đánh giá độ phù hợp và điều chỉnh trọng số; phối hợp Trợ lý AI của Khoa để giải thích vì sao hai bạn hợp nhau bằng ngôn ngữ tự nhiên.
- **Hoàn thành khi:** thêm một tiêu chí mới chỉ cần thêm một lớp, không sửa `MatchService`; có unit test cho từng tiêu chí và tổng điểm; có `@DataJpaTest` cho truy vấn lọc.
- **Phụ thuộc:** User, hồ sơ và dịch vụ Trợ lý AI của Khoa. Trong lúc chờ, dùng dữ liệu mẫu.

### 4.3 Huy: Nhóm học tập, Chat và Thông báo realtime

- **Sở hữu:** package `group`, `chat`; bảng `study_groups`, `group_members`, `group_invitations`, `chat_messages`, `notifications`.
- **Công việc chi tiết (làm luôn):**
  - Tạo nhóm (tên, môn, sức chứa, mô tả), người tạo là trưởng nhóm. Merge bảng `study_groups` sớm.
  - Mời, chấp nhận, từ chối lời mời; rời nhóm; trưởng nhóm xóa thành viên; kiểm tra sức chứa và lời mời trùng.
  - Chat nhóm realtime bằng Spring WebSocket (STOMP): chỉ thành viên nhóm gửi và nhận được, lưu lịch sử có phân trang, hiển thị trạng thái đang gõ.
  - Tóm tắt chat nhóm thành checklist buổi học bằng Trợ lý AI (phối hợp với dịch vụ AI của Khoa).
  - Thông báo realtime và trang thông báo (đã đọc, chưa đọc). Định nghĩa các event (ví dụ `InvitationSentEvent`, `BookingApprovedEvent`) trong `common.event` ở PR đầu tiên để module khác phát event, Huy lắng nghe bằng `ApplicationEventPublisher` (Observer).
  - Bảo mật WebSocket: kênh chat yêu cầu đăng nhập, không đăng ký nghe được kênh của nhóm khác.
- **Hoàn thành khi:** người ngoài nhóm không đọc hay gửi được tin; mở lại trang vẫn thấy lịch sử chat; có test cho quy tắc nhóm.
- **Phụ thuộc:** User và dịch vụ Trợ lý AI của Khoa.

### 4.4 Lịch: Phòng học và Đặt phòng

- **Sở hữu:** package `room`; bảng `rooms`, `bookings` (và dữ liệu check-in, điểm uy tín liên quan).
- **Công việc chi tiết (làm luôn):**
  - MANAGER quản lý phòng: mã, tòa, sức chứa, thiết bị, trạng thái, có tìm kiếm và phân trang.
  - Xem lịch trống theo ngày; trưởng nhóm đặt phòng cho nhóm; hủy đặt phòng.
  - Chống đặt trùng: truy vấn khoảng thời gian chồng lấn trong transaction, kết hợp `@Version` hoặc ràng buộc ở CSDL.
  - Vòng đời đặt phòng bằng State pattern với đầy đủ các trạng thái `PENDING`, `APPROVED`, `CHECKED_IN`, `NO_SHOW`, `REJECTED`, `CANCELLED`.
  - MANAGER duyệt hoặc từ chối, và phát event để Huy gửi thông báo.
  - Check-in QR, điểm uy tín và ghép phòng: check-in bằng mã QR, `@Scheduled` tự hủy đặt phòng sau 15 phút nếu không đến (`NO_SHOW`), giảm điểm uy tín khi vắng mặt; ghép nhiều nhóm nhỏ vào một phòng lớn khi nhiều nhóm có giờ trùng nhau để tối ưu việc dùng phòng.
- **Hoàn thành khi:** không đặt trùng được kể cả khi hai yêu cầu đến cùng lúc (có test); chuyển trạng thái sai (ví dụ đã hủy rồi duyệt) bị từ chối; người dùng chỉ hủy được đặt phòng của nhóm mình; luồng check-in QR và tự hủy sau 15 phút hoạt động đúng.
- **Phụ thuộc:** User của Khoa, `study_groups` của Huy.

### 4.5 Khang: Gợi ý phòng, Thống kê và Nhắc lịch

- **Sở hữu:** package `insight`; bảng `reminder_logs`.
- **Công việc chi tiết (làm luôn):**
  - Gợi ý phòng cho nhóm: nhận nhóm và ngày, lấy giờ chung từ Khương, sức chứa và thiết bị từ nhóm, danh sách phòng trống từ Lịch; trả top phòng phù hợp kèm lý do.
  - Dashboard thống kê cho MANAGER: tỷ lệ lấp đầy phòng, giờ cao điểm, phòng ít dùng và phòng bị bỏ trống (`NO_SHOW`). Dùng truy vấn tổng hợp trả thẳng DTO, vẽ biểu đồ bằng Chart.js.
  - Nhắc lịch và lịch tuần: nhắc buổi học và lịch đặt phòng qua email bằng `JavaMailSender` kết hợp `@Scheduled`, gửi trước giờ học và ghi `reminder_logs` để không gửi trùng; hiển thị lịch tuần.
- **Hoàn thành khi:** dashboard không bị lỗi N+1 (kiểm tra bằng log SQL); gợi ý phòng có test; nhắc lịch không gửi trùng và hiển thị được lịch tuần.
- **Phụ thuộc:** Khương (giờ chung), Lịch (phòng và đặt phòng), Huy (nhóm). Giai đoạn đầu làm dashboard và email trên dữ liệu mẫu, tích hợp sau.

## 5. Hợp đồng giữa các module

| Ai gọi     | Gọi gì                                  | Của ai                               |
| ---------- | --------------------------------------- | ------------------------------------ |
| Mọi module | Lớp tiện ích lấy người dùng hiện tại    | Khoa (`common`)                      |
| Khương     | Dữ liệu hồ sơ: môn học, giờ rảnh        | Khoa (`ProfileService`)              |
| Khương     | Dịch vụ AI giải thích match score       | Khoa (`AssistantService`)            |
| Huy        | Dịch vụ AI tóm tắt chat thành checklist | Khoa (`AssistantService`)            |
| Lịch       | Kiểm tra người dùng có phải trưởng nhóm | Huy (`GroupService`)                 |
| Khang      | Giờ rảnh chung của nhóm                 | Khương (`CommonAvailabilityService`) |
| Khang      | Danh sách phòng trống theo giờ          | Lịch (`RoomService`)                 |
| Khang      | Danh sách thành viên nhóm               | Huy (`GroupService`)                 |
| Mọi module | Phát event để gửi thông báo             | Huy lắng nghe                        |

Tên lớp và phương thức ở trên là đề xuất, mỗi người chốt chữ ký phương thức trong PR đầu tiên của module mình rồi báo cả nhóm để người khác gọi đúng.

## 6. Review chéo

- Khương và Huy duyệt PR của nhau; Lịch và Khang duyệt PR của nhau.
- Khoa duyệt mọi PR đụng tới bảo mật hoặc file dùng chung; Khương duyệt PR của Khoa.
- Mỗi PR cần ít nhất 1 người duyệt và phải điền đầy đủ checklist trong mẫu PR (đã chạy test, không commit bí mật, endpoint có phân quyền, đã đọc lại code do AI sinh ra).

## 7. Kiểm tra trước khi demo

- Mọi endpoint chưa đăng nhập đều bị chặn; sai role bị từ chối; dữ liệu người khác không truy cập được bằng cách đổi id trên URL.
- Không có mật khẩu hay API key nào trong repo (kiểm tra cả lịch sử commit).
- Không có lỗi N+1 ở các danh sách chính (xem log SQL); danh sách có phân trang.
- Đặt phòng không bị trùng khi hai người đặt cùng lúc.
- Mỗi người giải thích được module của mình: luồng xử lý, phân quyền, truy vấn và pattern đã dùng.
- Dữ liệu mẫu đủ để demo trọn luồng: tìm bạn, lập nhóm, chốt giờ chung, nhận gợi ý phòng, đặt và duyệt phòng, chat và thông báo.

---

## 8. Giai đoạn 4 — Nâng cấp thực tế & Chuẩn bị Deploy (Đợt bổ sung mới)

> **Lưu ý quan trọng cho thành viên và AI Agent:** Phần này là **đợt nâng cấp mới**, tách riêng hoàn toàn khỏi phần công việc nền tảng ở Mục 1–7 (đã hoàn thành). Khi triển khai, tuân thủ nghiêm quy ước trong `AGENTS.md`: chỉ sửa đúng package/module được giao, tạo migration Flyway mới (không sửa migration cũ), giữ nguyên bảo mật (`@PreAuthorize`, kiểm tra quyền sở hữu, CSRF, `th:text`), và viết unit test / `@DataJpaTest` / MockMvc test tương ứng.

### 8.1 Bối cảnh và mục tiêu đợt nâng cấp

Hệ thống đã có khung nghiệp vụ cốt lõi (Matching theo Strategy, Giao lịch rảnh nhóm, Gợi ý phòng, Chống đặt trùng bằng Pessimistic Lock, Chat WebSocket, Observer Notification, Email Reminder Scheduler, Manager Dashboard). Tuy nhiên, để **đáp ứng nhu cầu thực tế tại trường đại học**, đủ điều kiện **deploy thực tế** và **đạt điểm cao khi bảo vệ trước hội đồng**, đợt này giải quyết 3 khoảng trống lớn nhất:

1. **Trợ lý AI đạt chuẩn "Chứng minh giá trị & Xử lý lỗi" (không làm màu AI):** Khóa chặt phạm vi câu hỏi (từ chối ngoài lề StudyMate), kết nối trực tiếp dữ liệu thật của hệ thống (hồ sơ, lịch tuần, phòng trống, tìm bạn học, chat nhóm), xử lý trơn tru 2 kịch bản lỗi (**Case 1:** không có dữ liệu → báo rõ nguyên nhân + gợi ý thay thế; **Case 2:** AI hiểu sai → cho người dùng chỉnh sửa trực tiếp trước khi thực thi/lưu).
2. **Vòng đời đặt phòng sát thực tế đại học:** Xử lý nạn "đặt giữ chỗ rồi bỏ trống" bằng **Check-in mã 6 số / QR** + tự động chuyển `NO_SHOW` và giải phóng phòng sau 15 phút + **điểm uy tín** + **chống ôm phòng** + **báo cáo sự cố thiết bị sau buổi học**.
3. **Khép kín luồng làm việc nhóm học tập:** Nối trực tiếp **AI tóm tắt chat nhóm** vào khung chat thật (không bắt copy-paste), cho sửa checklist trước khi lưu thành **Checklist công việc nhóm**, và thêm **Bình chọn chốt lịch họp nhóm** nối thẳng sang đặt phòng.

### 8.2 Nguyên tắc phân công đợt này

Đợt này **không chia dàn trải đều cho cả 5 người**, mà chỉ phân cho **3 thành viên có luồng nghiệp vụ và module liên kết trực tiếp nhất** để đảm bảo khi thi vấn đáp cuối kỳ, mỗi bạn nắm trọn mạch nghiệp vụ của chính mình:

| Thành viên | Trạng thái đợt này | Gói công việc phụ trách |
| --- | --- | --- |
| **Khoa** | Nhận gói 8.3.1 | Nâng cấp Trợ lý AI StudyMate (Guardrail + Grounding dữ liệu thật + Xử lý lỗi & Editable UI) |
| **Lịch** | Nhận gói 8.3.2 | Vòng đời đặt phòng đại học (Check-in QR/6 số, Auto `NO_SHOW` 15 phút, Điểm uy tín, Chống ôm phòng, Báo cáo sự cố) |
| **Huy** | Nhận gói 8.3.3 | Tích hợp AI tóm tắt Chat nhóm (Editable) + Bảng Checklist công việc nhóm + Bình chọn chốt lịch họp |
| **Khương** | Không nhận gói lớn mới | Module `matching` đã hoàn thiện đầy đủ (Strategy + AI Search + AI Explain). Chỉ giữ ổn định contract `MatchService` / `MatchingAiSearchService` để Khoa gọi từ Trợ lý AI. |
| **Khang** | Phối hợp nhẹ (~15 phút) | Module `insight` đã hoàn thiện đầy đủ. Sau khi Lịch merge trạng thái `CHECKED_IN` và `NO_SHOW`, chỉ cần cập nhật nhỏ trong `DashboardQueryRepository` để tính thêm `CHECKED_IN` vào tỷ lệ lấp đầy phòng và biểu đồ giờ cao điểm. |

---

### 8.3 Chi tiết công việc từng thành viên (Giai đoạn 4)

#### 8.3.1 Khoa — Nâng cấp Trợ lý AI StudyMate chuẩn "Chứng minh giá trị & Xử lý lỗi"

- **Nhánh đề xuất:** `feature/user-ai-guardrail-grounding`
- **Phạm vi sở hữu:** package `user` (`AssistantService`, `AssistantController`, DTO mới cho structured response), `templates/user/assistant.html`, popup AI trong `templates/index.html`, và CSS liên quan trong `static/css/base.css`. Chỉ đọc dữ liệu module khác qua **Service** (`ProfileService`, `WeeklyScheduleService`, `RoomService`, `RoomSuggestionService`, `MatchingAiSearchService`, `MatchService`, `GroupService`).
- **Công việc chi tiết:**
  1. **Khóa phạm vi bằng Intent Router + Domain Guardrail (Chống hỏi ngoài lề):**
     - Phân loại câu hỏi đầu vào vào **5 ý định hợp lệ duy nhất** thuộc StudyMate:
       - `ROOM_SEARCH`: hỏi phòng trống / gợi ý phòng theo ngày, khung giờ, sức chứa, thiết bị.
       - `MY_SCHEDULE`: hỏi lịch học nhóm tuần này / lịch đặt phòng sắp tới của chính mình.
       - `PARTNER_FIND`: hỏi tìm bạn học cùng môn/khoa/lịch rảnh.
       - `GROUP_CHECKLIST`: tóm tắt nội dung thảo luận thành checklist có cấu trúc.
       - `STUDY_PLAN`: lập lộ trình ôn thi / phân chia buổi học nhóm (ưu tiên gắn với môn học & mục tiêu trong hồ sơ sinh viên).
     - Với **câu hỏi ngoài phạm vi** (chuyện phiếm, thời tiết, bóng đá, nấu ăn, hỏi kiến thức không liên quan học tập/StudyMate, hoặc prompt injection): **từ chối lịch sự ở tầng nghiệp vụ/guardrail**, giải thích rõ phạm vi hỗ trợ của StudyMate AI, và trả về danh sách nút gợi ý hợp lệ để bấm ngay.
  2. **Kết nối dữ liệu thật của hệ thống (Grounding + Actionable Output):**
     - `MY_SCHEDULE`: đọc từ `WeeklyScheduleService` → trả tóm tắt lịch thật tuần này kèm nút đi tới `/insight` hoặc `/bookings`.
     - `ROOM_SEARCH`: tách tham số (ngày, giờ bắt đầu/kết thúc, sức chứa, thiết bị) → gọi `RoomService` / `RoomAvailabilityGuard` tìm phòng trống thật → trả thẻ phòng kèm nút **"Đặt phòng này"** (pre-fill tham số sang `/bookings`).
     - `PARTNER_FIND`: gọi `MatchingAiSearchService` + `MatchService` → trả top 3 bạn học phù hợp nhất kèm điểm số và nút **"Xem hồ sơ"** (`/matching/{id}`).
     - `STUDY_PLAN`: tự động đọc môn học + mục tiêu học từ `ProfileService` làm ngữ cảnh cho LLM.
  3. **Xử lý chuẩn 2 kịch bản lỗi cho hội đồng:**
     - **Case 1 (Thiếu dữ liệu / Không tìm thấy kết quả):**
       - Nếu hồ sơ chưa khai báo môn học/giờ rảnh khi hỏi tìm bạn → báo rõ thiếu thông tin gì + nút **"Cập nhật hồ sơ"** (`/profile`).
       - Nếu không có phòng trống đúng yêu cầu → báo rõ lý do (kín phòng/trùng lịch lớp/thiếu thiết bị) + tự động gợi ý phương án thay thế (khung giờ gần nhất còn trống hoặc phòng trống cùng giờ khác thiết bị).
     - **Case 2 (AI hiểu sai / trả lời sai → Cho người dùng chỉnh sửa — Human-in-the-loop):**
       - Trả về các tham số AI vừa hiểu dưới dạng JSON có cấu trúc (`extractedParams` / `editableChecklist`).
       - Trên UI (`assistant.html` và popup `index.html`), cho phép người dùng **sửa trực tiếp bộ lọc AI vừa tách** (ngày, giờ, sức chứa, thiết bị hoặc khoa/môn) rồi bấm **"Tìm lại"**; với checklist thì cho **sửa chữ, thêm dòng, xóa dòng** ngay trong khung kết quả.
  4. **Cung cấp Contract chuẩn cho Huy (`group`/`chat`):**
     - Bổ sung method trả danh sách item checklist có cấu trúc trong `AssistantService` (ví dụ `List<String> extractChecklistItems(...)` hoặc trả kèm `List<String> checklistItems` trong `AssistantResponseDto`) kèm fallback ổn định khi LLM lỗi/hết quota để Huy tích hợp trực tiếp vào màn hình Chat nhóm.
- **Tiêu chí hoàn thành:**
  - Hỏi câu ngoài phạm vi (VD: *"Hôm nay ăn gì?"*, *"Giá vàng hôm nay"*) → bị chặn đúng phạm vi, không trả lời lạc đề, hiện chip gợi ý.
  - Hỏi tìm phòng / lịch tuần / tìm bạn → trả dữ liệu thật từ DB kèm nút hành động và thanh chỉnh sửa tham số khi AI hiểu sai.
  - Có unit test kiểm tra: chặn ngoài phạm vi, Case 1 thiếu dữ liệu/không tìm thấy phòng, Case 2 parse & fallback khi LLM lỗi/timeout, và rate-limit.
- **Câu hỏi vấn đáp thầy có thể hỏi:** Làm sao kiểm soát AI không bịa dữ liệu (hallucination) và không trả lời ngoài phạm vi; vì sao cần fallback và human-in-the-loop; cách tách dữ liệu có cấu trúc từ LLM để nối với Service trong Spring Boot.

---

#### 8.3.2 Lịch — Vòng đời Đặt phòng Đại học thực tế (Check-in QR/mã 6 số, Auto `NO_SHOW`, Điểm uy tín, Chống ôm phòng & Báo cáo sự cố)

- **Nhánh đề xuất:** `feature/room-checkin-noshow-reputation`
- **Phạm vi sở hữu:** package `room` (`entity`, `state`, `service`, `repository`, `controller`, `dto`, `event`), migration Flyway mới trong `db/migration`, và giao diện trong `templates/room/` (kèm JS nhỏ nếu cần trong `static/js/`).
- **Công việc chi tiết:**
  1. **Hoàn thiện State Pattern đầy đủ 6 trạng thái (`BookingStatus` & `room/state`):**
     - Bổ sung `CHECKED_IN` ("Đã check-in") và `NO_SHOW` ("Vắng mặt") vào `BookingStatus` (cập nhật `ACTIVE_STATUSES` gồm `PENDING`, `APPROVED`, `CHECKED_IN` để phòng đang check-in vẫn giữ chỗ, còn `NO_SHOW` tự động giải phóng phòng).
     - Tạo `CheckedInState` và `NoShowState` theo đúng **State Pattern** trong `com.studymate.room.state`:
       - `APPROVED` → `CHECKED_IN` (check-in hợp lệ), `NO_SHOW` (quá giờ 15 phút không check-in), `CANCELLED` (hủy trước giờ).
       - `CHECKED_IN` → `COMPLETED` (trả phòng).
       - `NO_SHOW` → trạng thái kết thúc (từ chối mọi chuyển trạng thái khác bằng `InvalidBookingStateException`).
     - Sử dụng sẵn token màu `--status-checkin-*` và `--status-noshow-*` đã định nghĩa trong `tokens.css`.
  2. **Check-in bằng mã 6 số & QR Code:**
     - Migration mới thêm các cột cho `bookings`: `check_in_code` (6 ký tự chữ-số duy nhất), `checked_in_at`, `checked_in_by_user_id`.
     - Khi Manager duyệt (`APPROVED`), tự sinh `check_in_code`. Hiển thị mã check-in + mã QR (render nhẹ ở client hoặc URL check-in có kiểm tra quyền) trong chi tiết đơn của sinh viên.
     - Cho phép check-in trong khung hợp lệ (từ **10 phút trước `startTime`** đến **15 phút sau `startTime`**) bởi trưởng nhóm/thành viên nhóm (nhập đúng mã 6 số) hoặc Manager xác nhận trực tiếp tại quầy.
  3. **Tự động giải phóng phòng sau 15 phút (`@Scheduled` Auto-Release) & Điểm uy tín:**
     - Job `@Scheduled` (chạy mỗi 1–2 phút, cấu hình bật/tắt được qua property để dễ test) tìm các đơn `APPROVED` có `startTime <= now - 15 phút` và chưa check-in → chuyển sang `NO_SHOW` qua State Pattern, tự động giải phóng phòng cho người khác đặt.
     - Phát event `BookingNoShowEvent` (định nghĩa trong `com.studymate.room.event`) để Huy lắng nghe gửi thông báo.
     - Tạo bảng điểm uy tín riêng trong module `room` (ví dụ `booking_reputations` / `reputation_logs` tham chiếu theo `user_id`, mặc định `100` điểm):
       - Trả phòng đúng hẹn (`COMPLETED` sau `CHECKED_IN`): `+2` điểm (tối đa 100).
       - Vắng mặt (`NO_SHOW`): `-15` điểm.
       - Hủy sát giờ (< 30 phút trước `startTime`): `-5` điểm.
       - Nếu điểm uy tín `< 50`: tạm khóa quyền đặt phòng mới (hoặc bắt buộc Manager duyệt kỹ kèm cảnh báo đỏ trên màn hình duyệt).
  4. **Chính sách chống "ôm phòng" (Booking Quota) & Duyệt nhanh thông minh:**
     - Ràng buộc nghiệp vụ ngay trong `BookingService.createBooking`:
       - Thời lượng mỗi lượt đặt từ **30 phút đến tối đa 3 giờ (180 phút)**.
       - Mỗi nhóm tối đa **2 đơn đang giữ chỗ** (`PENDING`/`APPROVED`/`CHECKED_IN`) cùng lúc.
       - Một nhóm không được đặt **2 phòng trùng khung giờ** với nhau.
     - Hiển thị điểm uy tín của người đặt ngay trên danh sách duyệt phòng của Manager (hỗ trợ lọc/cảnh báo các nhóm uy tín thấp hoặc bật chế độ tự động duyệt cho phòng nhỏ nếu điểm uy tín `>= 85`).
  5. **Báo cáo sự cố cơ sở vật chất sau buổi học (`room_issue_reports`):**
     - Tạo bảng `room_issue_reports` (`id`, `room_id`, `booking_id`, `reported_by_user_id`, `category`, `description`, `status` [`OPEN`, `RESOLVED`], `created_at`, `resolved_at`).
     - Sau khi check-in/trả phòng, sinh viên có thể gửi báo cáo nhanh sự cố phòng (máy chiếu hỏng, máy lạnh không mát, thiếu bảng/bút…).
     - Manager xem danh sách sự cố theo phòng ngay tại `/manager/rooms`, đánh dấu đã xử lý hoặc bấm 1 nút chuyển sang tạo `RoomBlock` khóa phòng bảo trì.
- **Tiêu chí hoàn thành:**
  - Test chuyển trạng thái đầy đủ 6 state (`Pending`, `Approved`, `CheckedIn`, `Completed`, `NoShow`, `Cancelled`, `Rejected`); chuyển sai bị ném `InvalidBookingStateException`.
  - Test check-in sai mã / ngoài khung giờ bị từ chối; đúng mã chuyển `CHECKED_IN`.
  - Test job auto `NO_SHOW`: đơn quá 15 phút tự chuyển `NO_SHOW`, phòng đặt lại được ngay, điểm uy tín giảm đúng mức.
  - Test các luật chống ôm phòng (>3h, >2 đơn active, trùng giờ khác phòng của cùng 1 nhóm) đều bị chặn; phân quyền MockMvc đảm bảo sinh viên không thể check-in/báo cáo hộ đơn nhóm khác.
- **Câu hỏi vấn đáp thầy có thể hỏi:** Vì sao dùng State Pattern cho vòng đời booking thay vì `if/else`; làm sao tránh race condition giữa job tự động hủy `NO_SHOW` và sinh viên bấm check-in đúng phút thứ 15; thiết kế bảng điểm uy tín thế nào để truy vết được lịch sử cộng/trừ.

---

#### 8.3.3 Huy — AI Tóm tắt Chat nhóm trực tiếp (Editable), Checklist công việc & Bình chọn chốt lịch họp

- **Nhánh đề xuất:** `feature/group-chat-ai-checklist-poll`
- **Phạm vi sở hữu:** package `group`, `chat` (`entity`, `repository`, `service`, `controller`, `dto`), migration Flyway mới trong `db/migration`, giao diện `templates/chat/index.html`, `templates/group/detail.html`. Gọi dịch vụ AI của Khoa qua `AssistantService` (không chọc trực tiếp API LLM).
- **Công việc chi tiết:**
  1. **Nút "AI tóm tắt chat thành Checklist" ngay trên màn hình Chat nhóm (`/chat`):**
     - Thêm nút bấm trên header khung chat nhóm (chỉ thành viên nhóm mới gọi được, kiểm tra `groupService.isGroupMember`).
     - Backend kéo trực tiếp **20–40 tin nhắn văn bản gần nhất** từ `ChatMessageRepository` của nhóm đó (không còn bắt người dùng tự copy-paste).
     - Gọi `AssistantService` của Khoa để trích xuất danh sách đầu việc dự kiến.
     - **Xử lý Case 1 (Thiếu dữ liệu):** Nếu nhóm chưa có đủ tin nhắn (ví dụ `< 3` tin văn bản) → báo rõ *"Cần ít nhất 3 tin nhắn trao đổi để AI tổng hợp checklist"* và gợi ý tạo đầu việc thủ công.
     - **Xử lý Case 2 (AI sai → Cho chỉnh sửa — Human-in-the-loop):** Mở modal/panel xem trước bản nháp checklist AI vừa tạo; thành viên có thể **sửa chữ từng dòng, xóa dòng sai, thêm dòng mới, chọn người phụ trách (từ thành viên nhóm) và hạn hoàn thành**, rồi mới bấm **"Lưu vào Checklist nhóm"** (tùy chọn gửi kèm 1 tin nhắn tóm tắt vào khung chat WebSocket để cả nhóm thấy ngay).
  2. **Bảng Checklist Công việc nhóm (`group_tasks`):**
     - Migration mới tạo bảng `group_tasks` (`id`, `group_id`, `title`, `assignee_user_id`, `due_date`, `completed`, `source_type` [`MANUAL`, `AI_SUMMARY`], `created_by_user_id`, `created_at`, `updated_at`).
     - Hiển thị tab/panel **Công việc nhóm** trong `/groups/{id}` và drawer/panel gọn ở `/chat`: thêm mới, tích hoàn thành/bỏ tích, phân công thành viên, lọc việc chưa xong, xóa (chỉ thành viên nhóm; kiểm tra quyền sở hữu chặt ở Service).
  3. **Bình chọn chốt lịch họp nhóm (`group_schedule_polls` & `group_schedule_poll_votes`):**
     - Trong trang chi tiết nhóm `/groups/{id}` (hoặc từ giờ rảnh chung của nhóm), thành viên/trưởng nhóm tạo nhanh **Bình chọn lịch họp** gồm tiêu đề + 2 đến 4 khung giờ đề xuất (ngày, giờ bắt đầu, giờ kết thúc).
     - Các thành viên trong nhóm bấm bình chọn (có thể chọn nhiều khung rảnh, đổi lựa chọn) và xem trực quan khung giờ nào nhiều người rảnh nhất.
     - Trưởng nhóm bấm **"Chốt lịch & Đặt phòng"** → đóng poll, phát thông báo cho cả nhóm, và điều hướng sang `/bookings` (hoặc `/insight`) với tham số `groupId`, `date`, `startTime`, `endTime` đã điền sẵn.
  4. **Bổ sung Observer cho sự kiện mới:**
     - Cập nhật `NotificationEventListener` để lắng nghe `BookingNoShowEvent` từ module `room` của Lịch (và event khi chốt poll lịch họp nhóm) nhằm gửi thông báo đến toàn bộ thành viên nhóm.
- **Tiêu chí hoàn thành:**
  - Bấm "AI tóm tắt chat" trong `/chat` tự lấy tin nhắn thật của nhóm, cho sửa từng mục trước khi lưu vào `group_tasks`, và người ngoài nhóm bị chặn `403`.
  - CRUD + toggle hoàn thành `group_tasks` hoạt động mượt, lưu bền vững sau reload.
  - Tạo poll → thành viên vote → trưởng nhóm chốt lịch chuyển thẳng sang trang đặt phòng đã điền sẵn giờ.
  - Có unit test / `@DataJpaTest` / MockMvc test cho quyền thành viên nhóm trên AI summary, `group_tasks`, và `group_schedule_polls`.
- **Câu hỏi vấn đáp thầy có thể hỏi:** Vì sao phải cho người dùng sửa checklist AI trước khi lưu vào DB; làm sao kiểm soát quyền truy cập ở cả REST API lẫn WebSocket để người ngoài nhóm không xem trộm được chat hay task của nhóm khác; cơ chế Observer giúp tách rời module `room` và `chat` ra sao.

---

### 8.4 Hợp đồng bổ sung & Thứ tự tích hợp (Giai đoạn 4)

| Thứ tự | Ai làm | Cung cấp gì | Ai dùng |
| --- | --- | --- | --- |
| 1 | **Khoa** | `AssistantService` bổ sung method trả danh sách checklist có cấu trúc + fallback ổn định | **Huy** gọi trong `ChatController`/`GroupTaskService` |
| 2 | **Lịch** | `BookingStatus` thêm `CHECKED_IN`, `NO_SHOW` + phát `BookingNoShowEvent` trong `room.event` | **Huy** lắng nghe trong `NotificationEventListener`; **Khang** cập nhật nhỏ SQL ở `DashboardQueryRepository` |
| 3 | **Huy** | Trang `/bookings` hoặc `/insight` nhận query param pre-fill (`groupId`, `date`, `startTime`, `endTime`) từ nút "Chốt lịch & Đặt phòng" | Phối hợp nhẹ chữ ký URL với **Lịch** / **Khoa** (chỉ dùng query param sẵn có hoặc thêm `@RequestParam(required = false)`) |

> **Lưu ý tránh xung đột Git:** Khoa, Lịch, Huy làm việc trên 3 package độc lập (`user`, `room`, `group`/`chat`) và mỗi người dùng timestamp Flyway migration riêng (`V<yyyyMMddHHmm>__...`). Nếu cần mở/chỉnh endpoint trong `SecurityConfig`, tạo ghi chú rõ để **Khoa** cập nhật tập trung.

### 8.5 Checklist kiểm tra trước khi Deploy & Bảo vệ cuối kỳ (Giai đoạn 4)

- **Kịch bản demo AI trước hội đồng (khớp 100% nguyên tắc "Chứng minh giá trị & Xử lý lỗi"):**
  1. Gõ 1 câu ngoài lề (VD: *"Thời tiết hôm nay thế nào?"*) → AI từ chối đúng phạm vi, không trả lời lạc đề, hiện gợi ý hợp lệ.
  2. Gõ câu hỏi có dữ liệu thật (VD: *"Chiều mai có phòng nào trên 6 chỗ có máy chiếu trống không?"*) → AI trả phòng trống thật từ DB + hiển thị thanh tham số đã tách cho phép sửa trực tiếp nếu muốn đổi giờ/thiết bị + nút đi tới đặt phòng.
  3. Gõ điều kiện không có kết quả (VD: phòng 100 chỗ hoặc chưa có hồ sơ) → AI báo rõ lý do + đưa gợi ý thay thế (Case 1).
  4. Vào Chat nhóm → bấm **"AI tóm tắt thành Checklist"** → sửa 1 dòng AI sinh ra (Case 2) → lưu vào bảng công việc nhóm.
- **Kịch bản demo Đặt phòng thực tế đại học:**
  1. Đặt phòng > 3 giờ hoặc nhóm đã có 2 đơn đang hoạt động → bị chặn bởi luật chống ôm phòng.
  2. Duyệt đơn → sinh mã check-in 6 số/QR → test check-in đúng mã thành công (`CHECKED_IN`) và test 1 đơn quá 15 phút tự chuyển `NO_SHOW` (giải phóng phòng + trừ điểm uy tín + bắn thông báo cho nhóm).
  3. Trả phòng → gửi báo cáo sự cố thiết bị → Manager thấy cảnh báo và khóa phòng bảo trì được ngay.
- **Kiểm tra kỹ thuật trước khi deploy:** chạy `.\mvnw.cmd test` xanh toàn bộ, không lộ API key/mật khẩu trong repo, kiểm tra hiển thị cả chế độ sáng/tối và mobile/desktop theo `docs/DESIGN.md`.
