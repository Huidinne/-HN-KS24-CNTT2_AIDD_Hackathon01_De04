# Đặc tả nghiệp vụ – BookNest (Đề 04)

Phạm vi: sửa lỗi tìm sách, thêm lọc theo thành viên, nhận sách (4.1); gia hạn có phạt và lịch sử (4.2); trả sách, điểm thưởng, báo cáo theo thành viên (4.3).
Quy ước kỹ thuật: xem [AGENTS.md](../AGENTS.md). Kế hoạch: [plan.md](plan.md).

## 0. Quy ước chung

- `TODAY` = giá trị `BOOKNEST_TODAY` trong `.env` (mặc định 2026-12-22), đọc qua `LoanService.getToday()`.
- Phiếu đang giữ = `RESERVED` hoặc `BORROWED`; tối đa 3 phiếu/thành viên (đã có sẵn, không đổi).
- `lateDays(due) = max(0, TODAY − due)` (số ngày lịch).
- **Phạt trễ** `lateFine(book, n)`:
  - `n ≤ 0` → 0.
  - ngày 1..3: `1 × dailyFine`/ngày; từ ngày 4: `2 × dailyFine`/ngày.
  - kết quả `min(tổng, book.price)` – trần áp dụng cho **mỗi lần tính** (mỗi lần gia hạn, lần trả).
  - Ví dụ: dailyFine 4.000, n = 5 → 3×4.000 + 2×8.000 = 28.000.
- Lỗi: `{ "error": "..." }`; 400 dữ liệu sai → 404 không tìm thấy → 409 vi phạm trạng thái/quy tắc (kiểm theo đúng thứ tự này).

## 1. API

| Mục | Phương thức & đường dẫn | Đầu vào | Thành công |
|---|---|---|---|
| có sẵn | `GET /api/books`, `GET /api/members`, `GET /api/health` | – | 200 |
| 4.1 | `GET /api/loans?status=&keyword=&memberId=` | query, đều không bắt buộc | 200 `{loans:[...]}` |
| có sẵn | `POST /api/loans` | `{memberId, bookId, borrowDate}` | 201 `{loan}` |
| 4.1 | `POST /api/loans/{id}/pickup` | – | 200 `{loan}` |
| 4.2 | `POST /api/loans/{id}/renew` | `{"extraDays": 3}` | 200 `{loan, fine, history}` |
| 4.2 | `GET /api/loans/{id}/renewals` | – | 200 `{history:[...]}` |
| 4.3 | `POST /api/loans/{id}/return` | `{"condition":"GOOD"\|"MINOR_DAMAGE"}` hoặc không gửi body | 200 `{loan}` |
| 4.3 | `GET /api/reports/members?from=YYYY-MM-DD&to=YYYY-MM-DD` | query bắt buộc | 200 `{from, to, rows:[...]}` |

## 2. Mục 4.1 – Tìm sách, lọc thành viên, nhận sách

### 2.1 Tìm theo tên sách (sửa lỗi)
- `keyword` được `trim()` rồi so khớp **chứa** (contains), không phân biệt hoa thường (`toLowerCase(Locale.ROOT)` cả hai phía).
- `keyword` rỗng hoặc chỉ có khoảng trắng → coi như không lọc.
- Kết hợp được với `status` và `memberId` (AND).

### 2.2 Lọc theo thành viên
- `memberId` không gửi hoặc rỗng (`memberId=`) → không lọc (ứng với lựa chọn "Tất cả thành viên" trên giao diện).
- `memberId` phải khớp `^[1-9][0-9]{0,17}$` (số nguyên dương, không dấu, không thập phân). Sai (`abc`, `0`, `-1`, `1.5`, ` 2`) → **400**.
- Đúng định dạng nhưng thành viên không tồn tại → **404**.
- `status` sai → 400 (giữ hành vi cũ).

### 2.3 Nhận sách `POST /api/loans/{id}/pickup`
- Phiếu không tồn tại → 404.
- Trạng thái ≠ `RESERVED` → 409.
- Chỉ nhận khi `borrowDate ≤ TODAY ≤ borrowDate + 2`. Trước `borrowDate` (chưa tới ngày) hoặc sau `borrowDate + 2` (hết hạn giữ) → 409.
- Thành công: `status = BORROWED`; `borrowDate`, `dueDate` **giữ nguyên**.

### 2.4 Ca kiểm 4.1 (dữ liệu init.sql, TODAY = 2026-12-22)
| Đầu vào | Kỳ vọng |
|---|---|
| `keyword=harry` | #1, #6, #10, #13, #14, #20 |
| `keyword=%20Clean%20Code` | #2, #9, #15 |
| `keyword=harry&status=BORROWED` | #6, #10, #20 |
| `keyword=%20%20%20` | 20 phiếu |
| `memberId=3&status=BORROWED` | #9, #10 |
| `memberId=abc` / `memberId=0` | 400 |
| `memberId=99` | 404 |
| pickup #4 (hẹn 12-20, TODAY = hẹn + 2) | 200, BORROWED, ngày giữ nguyên |
| pickup #1 (hẹn 12-22) | 200 |
| pickup #2 (hẹn 12-24) | 409 chưa tới ngày |
| pickup #3 (hẹn 12-18) | 409 hết hạn giữ |
| pickup #5 (BORROWED) | 409 |
| pickup #999 | 404 |

## 3. Mục 4.2 – Gia hạn

### 3.1 Kiểm tra (theo thứ tự)
1. `extraDays`: phải có trong body JSON, là **số nguyên JSON** (Jackson `isIntegralNumber`), 1..7. Thiếu, `null`, `2.5`, `3.0`, `"3"`, `"abc"`, `0`, `8`, body rỗng, JSON hỏng → **400**.
2. Phiếu không tồn tại → 404.
3. Trạng thái ≠ `BORROWED` → 409.
4. `overdue = lateDays(dueDate)`; `overdue > 5` → 409.
5. `renewalCount ≥ 2` → 409 (lần 1, lần 2 được; lần 3 bị chặn).
6. Hạn mức thành viên: `Σ renewedDays` của **mọi phiếu BORROWED** của thành viên (gồm cả phiếu đang gia hạn) `+ extraDays > 10` → 409. Đúng bằng 10 vẫn được. Phiếu RETURNED/CANCELLED/RESERVED không tính.

### 3.2 Kết quả
- `overdue = 0`: `newDue = dueDate + extraDays`, `fine = 0`.
- `overdue ≥ 1`: `newDue = TODAY + extraDays`, `fine = lateFine(book, overdue)`.
- Cập nhật phiếu: `dueDate = newDue`, `renewalCount += 1`, `renewedDays += extraDays`, `renewalFine += fine`.
- Ghi 1 dòng vào bảng `renewal_history` (tạo bởi Hibernate):
  `id, loan_id (FK loans.id), old_due_date, new_due_date, extra_days, fine, renewed_on (=TODAY)`.
- Phản hồi: `{ loan, fine, history }` – `history` là toàn bộ lịch sử của phiếu, tăng dần theo id.
- Gia hạn + ghi lịch sử trong một transaction.

### 3.3 Ca kiểm 4.2 (TODAY = 2026-12-22)
| Đầu vào | Kỳ vọng |
|---|---|
| #5 (hạn 12-24) `extraDays 3` | 200, hạn mới 12-27, fine 0 |
| #5 lần 2 `extraDays 2` | 200 (lần 2 vẫn được), hạn 12-29 |
| #5 lần 3 `extraDays 1` | 409 |
| #6 (hạn 12-19, quá 3 ngày, phạt ngày 5.000) `extraDays 7` | 200, hạn 12-29, fine 15.000 |
| phiếu quá hạn 5 ngày (thêm bằng SQL: sách 4, hạn 12-17) `extraDays 1` | 200, fine 3×8.000 + 2×16.000 = 56.000, hạn 12-23 |
| phiếu quá hạn 4 ngày (sách 4, hạn 12-18) | fine 3×8.000 + 1×16.000 = 40.000 |
| #7 (quá hạn 7 ngày) | 409 |
| #10 (thành viên 3, #9 đã gia hạn 7 ngày) `extraDays 4` | 409 (7+4 = 11 > 10) |
| #10 `extraDays 3` | 200 (7+3 = 10; #17 RETURNED 7 ngày không tính) |
| #9 (đã gia hạn 2 lần) | 409 |
| #1 RESERVED / #13 RETURNED / #12 CANCELLED | 409 |
| #999 | 404 |
| `extraDays`: `2.5`, `"3"`, `"abc"`, `0`, `8`, thiếu | 400 |
| `GET /api/loans/5/renewals` | 2 dòng lịch sử, còn nguyên sau khi khởi động lại backend |

## 4. Mục 4.3 – Trả sách, điểm thưởng, báo cáo

### 4.1 Trả sách `POST /api/loans/{id}/return`
1. `condition`: không gửi body / không có trường / `null` → `GOOD`. Chỉ chấp nhận chuỗi đúng `GOOD` hoặc `MINOR_DAMAGE` (phân biệt hoa thường). Khác (`"BROKEN"`, `""`, `"good"`, `5`) → **400**.
2. Phiếu không tồn tại → 404.
3. Trạng thái ≠ `BORROWED` → 409 (RESERVED chưa nhận sách, RETURNED, CANCELLED).
4. `late = lateDays(dueDate)`, `lateFine = lateFine(book, late)` (có trần giá sách).
5. Điểm thưởng với `GOOD`:
   - `late = 0` → +10; `1 ≤ late ≤ 3` → 0; `late ≥ 4` → −10.
6. `newPoints = max(0, points + delta)`; `pointsChange = newPoints − points` (VD 8 điểm, −10 → 0, pointsChange = −8).
7. Lưu: `status = RETURNED`, `returnedDate = TODAY`, `lateFine`, `damageFee`, `pointsChange`, `returnCondition`; cập nhật `members.points`. Một transaction.
8. Sau RETURNED: gia hạn, nhận sách, trả lại → 409.

### 4.2 QUY TẮC TỰ QUYẾT – Trả sách hỏng nhẹ (`MINOR_DAMAGE`)

- **Câu hỏi:** Khi thành viên trả sách bị hỏng nhẹ thì thư viện có thu phí không, thu bao nhiêu, và điểm thưởng bị ảnh hưởng thế nào?
- **Quyết định:**
  1. Thu **phí hỏng sách** `damageFee = floor(book.price × 10 / 100)` (10% giá sách, số nguyên VND), lưu cột `damage_fee`.
  2. Phạt trễ `lateFine` vẫn tính như sách `GOOD` (độc lập với phí hỏng).
  3. Điểm thưởng: **không được cộng +10** khi trả đúng hạn (delta = 0). Trễ 1–3 ngày: 0. Trễ ≥ 4 ngày: −10 (như GOOD, không âm). Tức là `delta(MINOR_DAMAGE) = min(0, delta(GOOD))`.
  4. Phí hỏng **không** cộng vào "tổng phạt" của báo cáo (đúng yêu cầu đề).
- **Lý do:** hỏng nhẹ thì sách vẫn cho mượn được nhưng thư viện tốn chi phí sửa (dán gáy, bọc lại); tính theo % giá sách để công bằng giữa sách rẻ và sách đắt, và 10% đủ nhỏ để không nặng hơn phạt trễ. Điểm thưởng là phần thưởng cho việc giữ gìn tốt nên mất phần +10, nhưng không trừ thêm vì đã thu phí – tránh phạt hai lần cho cùng một lỗi.
- **Ca kiểm:** TODAY 2026-12-22, trả #11 (Sapiens, giá 240.000, hạn 12-28, thành viên 5 có 8 điểm) với `MINOR_DAMAGE` → 200, `lateFine = 0`, `damageFee = 24.000`, `pointsChange = 0`, thành viên 5 vẫn 8 điểm, `returnCondition = MINOR_DAMAGE`.

### 4.3 Báo cáo `GET /api/reports/members?from&to`
- `from`, `to` bắt buộc, định dạng `YYYY-MM-DD` và là ngày có thật (`2026-02-30` sai). Thiếu, sai định dạng, không có thật, `from > to` → 400. `from = to` hợp lệ.
- Lấy phiếu `RETURNED` có `from ≤ returnedDate ≤ to`, gom theo thành viên; chỉ thành viên có ≥ 1 phiếu mới có dòng.
- Mỗi dòng: `memberId, fullName, returnedCount, lateCount (returnedDate > dueDate), totalFine = Σ(renewalFine + lateFine)`. **Không** cộng `damageFee`.
- Sắp xếp `memberId` tăng dần, không xếp hạng.

### 4.4 Ca kiểm 4.3 (init.sql mới nạp, TODAY = 2026-12-22)
| Đầu vào | Kỳ vọng |
|---|---|
| trả #7 (hạn 12-15, trễ 7, sách 3.000/ngày, giá 45.000; TV5 8 điểm) | lateFine 3×3.000+4×6.000 = 33.000; pointsChange −8; TV5 = 0 |
| trả #20 (hạn 12-22, trễ 0, TV5) | lateFine 0; pointsChange +10 |
| trả #6 (hạn 12-19, trễ 3, 5.000/ngày) | lateFine 15.000; pointsChange 0 |
| trả #8 (trễ 22, giá 79.000) | 123.000 → trần 79.000; pointsChange −10 (25 → 15) |
| trả #11 `MINOR_DAMAGE` | như mục 4.2 |
| `condition: "BROKEN"` | 400 |
| trả #1 (RESERVED) | 409 |
| trả #999 | 404 |
| gia hạn / nhận sách / trả lại #8 sau khi trả | 409 |
| báo cáo `from=2026-12-01&to=2026-12-21` | TV1: 1/0/0; TV2: 1/1/70.000; TV3: 1/1/56.000; TV4: 1/1/10.000 |
| báo cáo thiếu `to`, `from=2026-02-30`, `from=2026/12/01`, `from > to` | 400 |

## 5. Giao diện React
- Bộ lọc: trạng thái, ô tìm tên sách, **ô chọn thành viên** (có "Tất cả thành viên").
- Bảng phiếu có cột thao tác: **Nhận sách** (phiếu RESERVED), **Gia hạn** (ô số ngày 1–7 + nút, phiếu BORROWED), **Trả sách** (chọn tình trạng + nút, phiếu BORROWED), **Lịch sử** (mở/đóng bảng lịch sử gia hạn lấy từ API).
- Thẻ **Báo cáo theo thành viên**: 2 ô ngày + nút Xem, bảng kết quả.
- Mọi lỗi hiện trong banner đỏ; thành công hiện banner xanh. Tải lại trang dữ liệu vẫn còn (lấy từ MySQL).

## 6. Ngoài phạm vi (không làm)
- Quản lý số bản sách trong kho, tạo/sửa/xoá sách và thành viên.
- Huỷ phiếu đặt giữ, tự động huỷ phiếu hết hạn giữ.
- Đăng nhập, phân quyền, phân trang.
- Thu tiền thực tế / trạng thái đã nộp phạt; hoàn tác trả sách hoặc gia hạn.
- Thay đổi `TODAY`, sửa `init.sql`, thêm thư viện mới.
- Mức hỏng khác `MINOR_DAMAGE` (mất sách, hỏng nặng).
