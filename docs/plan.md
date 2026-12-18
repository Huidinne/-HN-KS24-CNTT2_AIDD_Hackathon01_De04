# Kế hoạch thực hiện – BookNest (Đề 04)

Mỗi bước giao cho agent một việc nhỏ, kèm tệp được sửa và cách kiểm. Bước chỉ "xong" khi cách kiểm cho kết quả đúng như [spec.md](spec.md). Commit sau mỗi bước.

| # | Việc | Tệp được sửa | Cách kiểm | Commit |
|---|---|---|---|---|
| 0 | Commit starter-kit nguyên bản; viết AGENTS.md, spec, plan | `AGENTS.md`, `docs/*` | `git log` có commit đầu chưa sửa; `git status` không có `.env` | `docs: ...` |
| 1 | 4.1 Backend: sửa tìm kiếm (trim + không phân biệt hoa thường), thêm `memberId` | `LoanService`, `LoanController` | `curl "…/api/loans?keyword=harry"` → 6 phiếu; `?keyword=%20Clean%20Code` → #2,#9,#15; `?memberId=abc` → 400; `?memberId=99` → 404 | `fix(4.1): ...` |
| 2 | 4.1 Backend: `POST /api/loans/{id}/pickup` | `LoanService`, `LoanController` | pickup #4 → 200; #2, #3, #5 → 409; #999 → 404 | `feat(4.1): ...` |
| 3 | Hàm `calculateLateFine` + unit test | `LoanService`, `src/test/.../LateFineCalculatorTest` | `gradlew test` xanh: 0 ngày → 0; 3 ngày × 5.000 = 15.000; 5 ngày × 4.000 = 28.000; 22 ngày × 3.000 giá 79.000 → 79.000 | cùng bước 4 |
| 4 | 4.2 Backend: entity `RenewalHistory`, repo, `POST /renew`, `GET /renewals` | `model/RenewalHistory`, `repository/RenewalHistoryRepository`, `LoanRepository`, `LoanService`, `LoanController`, `GlobalExceptionHandler` | Chạy mọi ca bảng 3.3 spec; `SELECT * FROM renewal_history` có dòng; khởi động lại backend vẫn còn | `feat(4.2): ...` |
| 5 | 4.3 Backend: `POST /return` (có quy tắc MINOR_DAMAGE) | `LoanService`, `LoanController`, `MemberRepository` | Ca bảng 4.4 spec; kiểm `GET /api/members` điểm thay đổi đúng | `feat(4.3): ...` |
| 6 | 4.3 Backend: báo cáo `GET /api/reports/members` | `controller/ReportController`, `dto/MemberReportRow`, `LoanRepository`, `LoanService` | from=12-01, to=12-21 khớp spec; 4 ca 400 | cùng bước 5 |
| 7 | Frontend: lọc thành viên, nút Nhận/Gia hạn/Trả/Lịch sử, thẻ báo cáo | `frontend/src/App.jsx`, `src/api/loansApi.js`, `styles.css` | `npm run build` không lỗi; thao tác tay trên http://localhost:5173, F5 dữ liệu còn, Console không lỗi đỏ | `feat(ui): ...` |
| 8 | Hồi quy chức năng cũ | – | tạo phiếu mới → 201 RESERVED; thành viên giữ 3 phiếu → 409; lọc trạng thái đúng | – |
| 9 | Bằng chứng & phản biện | `submission.md` | nạp lại init.sql, chạy lại các ca, dán đầu ra thật; `git diff --stat` | `docs: submission` |

## Rủi ro & cách xử lý
- Bảng `renewal_history` bị xoá khi chạy lại `init.sql` → Hibernate (`ddl-auto=update`) tạo lại khi khởi động backend; luôn dừng backend trước khi nạp lại.
- Gradle cần JDK 17: đặt `JAVA_HOME` = JDK 17 trước khi chạy `gradlew`.
- Không có phiếu nào quá hạn 4–5 ngày trong dữ liệu mẫu → khi lấy bằng chứng, thêm 1 phiếu thử bằng SQL (ghi rõ lệnh trong submission.md) và có unit test cho công thức phạt.
