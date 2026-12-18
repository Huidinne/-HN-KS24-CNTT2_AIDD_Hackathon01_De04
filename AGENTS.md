# AGENTS.md – Quy ước dự án BookNest (dành cho coding agent)

Đọc tệp này trước mỗi lần làm việc. Mọi quy tắc nghiệp vụ nằm ở [docs/spec.md](docs/spec.md); thứ tự công việc ở [docs/plan.md](docs/plan.md).

## 1. Cấu trúc và công nghệ (không đổi)

| Thành phần | Công nghệ | Vị trí | Cổng |
|---|---|---|---|
| Backend | Java 17, Spring Boot 3.3, Spring Data JPA | `booknest-library/backend/` | 8080 |
| CSDL | MySQL 8, `booknest_db` | `booknest-library/database/init.sql` | 3306 |
| Frontend | React 18 + Vite 5 | `booknest-library/frontend/` | 5173 (proxy `/api` → 8080) |

- Không thêm thư viện mới (Gradle hoặc npm) nếu chưa được người dùng đồng ý.
- Không sửa `database/init.sql`, `.env`, `.env.example`, `build.gradle`, `vite.config.js`, `sample-agent.diff`.
- Bảng mới (lịch sử gia hạn) do Hibernate tạo nhờ `spring.jpa.hibernate.ddl-auto=update`, vì giảng viên chạy lại bằng một `init.sql` khác.

## 2. Quy tắc viết mã (kiểm chứng được)

1. Tên tệp, lớp, biến, hàm, bảng, cột mới: **tiếng Anh có nghĩa**. Bảng/cột: `snake_case`; Java: `camelCase`/`PascalCase`.
2. Logic nghiệp vụ chỉ nằm trong `service/`. Controller chỉ đọc tham số, gọi service, bọc kết quả trong `Map`.
3. Ngày hiện tại **luôn** lấy từ `LoanService.getToday()` (đọc `BOOKNEST_TODAY`). Cấm `LocalDate.now()`.
   - Kiểm: `grep -rn "LocalDate.now" backend/src` phải rỗng.
4. Không viết cứng id, ngày, số tiền, điểm của dữ liệu mẫu. Hằng số nghiệp vụ (14, 3, 2, 7, 5, 10, 10 điểm…) khai báo `public static final` có tên trong `LoanService`.
   - Kiểm: `grep -rnE "2026-|79000|150000" backend/src/main/java` chỉ được thấy giá trị mặc định của `booknest.today`.
5. Lỗi: ném `ApiException(HttpStatus, message)` → trả `{ "error": "..." }`. 400 = dữ liệu sai, 404 = không tìm thấy, 409 = sai trạng thái/quy tắc. Thứ tự kiểm: 400 (đầu vào) → 404 (tồn tại) → 409 (quy tắc).
6. Tiền và điểm là `int`. Điểm thành viên không bao giờ âm.
7. Thao tác ghi nhiều bảng (gia hạn, trả sách) đánh dấu `@Transactional`.
8. Frontend: mọi lời gọi API đặt trong `src/api/loansApi.js`; hiển thị lỗi backend qua `banner` (không `alert`, không lỗi đỏ ở Console).

## 3. Cách chạy và kiểm chứng (bắt buộc trước khi báo "xong")

```powershell
# Nạp lại dữ liệu (dừng backend trước) – trong booknest-library/
Get-Content database/init.sql | mysql -u root -p
# Backend – trong backend/ (JAVA_HOME trỏ tới JDK 17)
.\gradlew.bat bootRun
# Kiểm sống: http://localhost:8080/api/health → "today":"2026-12-22"
# Frontend – trong frontend/
npm install; npm run build; npm run dev
```

- Mỗi bước trong `docs/plan.md` chỉ được coi là xong khi đã **chạy thật** lệnh `curl.exe` ở cột "Cách kiểm" và kết quả khớp với ca kiểm trong `docs/spec.md`.
- Không chép lời báo cáo của agent vào `submission.md`; chỉ dán đầu ra thật của lệnh.

## 4. Git

- Commit nhỏ theo từng bước của kế hoạch, thông điệp dạng `feat(4.2): ...`, `fix(4.1): ...`, `docs: ...`.
- Không commit `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`. Trước khi commit chạy `git status` để kiểm.
- Chỉ sửa các tệp nằm trong phạm vi bước đang làm (xem cột "Tệp" trong kế hoạch).
