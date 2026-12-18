# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 04
- **Họ và tên:** Đinh Quang Huy
- **Lớp:** HN-KS  24-CNTT2
- **Link repository GitHub:** https://github.com/Huidinne/-HN-KS24-CNTT2_AIDD_Hackathon01_De04.git

- **Hệ điều hành:** Windows 11
- **Phiên bản Java, Node.js:** Java 17.0.12 (JDK 17 dùng cho `gradlew`), Node.js v26.15.0; MySQL 8.0.44

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp trả sách bị hỏng nhẹ (mục 4.3):

```text
Quy ước dự án cho agent : AGENTS.md
Đặc tả nghiệp vụ        : docs/spec.md  (API, trường hợp biên, ca kiểm cho 4.1/4.2/4.3, mục 6 "Ngoài phạm vi")
Kế hoạch chia bước      : docs/plan.md  (mỗi bước: tệp được sửa + cách kiểm + commit)

Quyết định trả sách hỏng nhẹ (MINOR_DAMAGE): docs/spec.md, mục 4.2 "QUY TẮC TỰ QUYẾT"
  - Thu damageFee = 10% giá sách (làm tròn xuống), lưu cột damage_fee; phạt trễ tính như GOOD.
  - Điểm: không được +10 khi đúng hạn (delta = min(0, delta của GOOD)); trễ >= 4 ngày vẫn -10, không âm.
  - Phí hỏng không cộng vào "tổng phạt" của báo cáo.
  - Mã: LoanService.pointsDelta / damageFee / returnLoan; unit test ReturnRulesTest.
  - Ca kiểm: trả #11 MINOR_DAMAGE -> damageFee 24.000, lateFine 0, pointsChange 0 (bằng chứng ở mục 4 bên dưới).

Bảng lịch sử gia hạn: renewal_history (id, loan_id FK, old_due_date, new_due_date, extra_days, fine, renewed_on),
do Hibernate tạo (ddl-auto=update) khi backend khởi động, nên chạy được với init.sql gốc hoặc bộ dữ liệu khác.

API đã thêm:
  GET  /api/loans?status=&keyword=&memberId=
  POST /api/loans/{id}/pickup
  POST /api/loans/{id}/renew        body {"extraDays": 1..7}
  GET  /api/loans/{id}/renewals
  POST /api/loans/{id}/return       body {"condition": "GOOD"|"MINOR_DAMAGE"} (không bắt buộc)
  GET  /api/reports/members?from=YYYY-MM-DD&to=YYYY-MM-DD
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Tìm sách, lọc theo thành viên, nhận sách)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: tìm `harry`, tìm có khoảng trắng ở đầu, lọc thành viên kết hợp trạng thái, `memberId` sai, nhận sách chưa tới ngày, nhận sách hết hạn giữ, phiếu không tồn tại).

```shell
# Trong booknest-library/: dừng backend, nạp lại dữ liệu, chạy lại backend (JDK 17)
Get-Content database/init.sql | mysql -u root -p
cd backend; .\gradlew.bat bootRun
# Gọi API bằng curl (Git Bash). Với GET danh sách phiếu, JSON được tóm tắt thành "id | status | memberId | book"
# bằng một lệnh node đọc đúng phản hồi đó; các lệnh khác in nguyên văn body + mã HTTP.
```

```text
$ curl -X GET "http://localhost:8080/api/health"
{"today":"2026-12-22","ok":true}
-> HTTP 200

$ curl "http://localhost:8080/api/loans?keyword=harry"   (tóm tắt: id | status | memberId | book)
count=6
#1 | RESERVED | m1 | Harry Potter and the Chamber of Secrets
#6 | BORROWED | m2 | Harry Potter and the Prisoner of Azkaban
#10 | BORROWED | m3 | Harry Potter and the Chamber of Secrets
#13 | RETURNED | m1 | Harry Potter and the Chamber of Secrets
#14 | RETURNED | m4 | Harry Potter and the Prisoner of Azkaban
#20 | BORROWED | m5 | Harry Potter and the Prisoner of Azkaban
-> HTTP 200

$ curl "http://localhost:8080/api/loans?keyword=%20Clean%20Code"   (tóm tắt: id | status | memberId | book)
count=3
#2 | RESERVED | m2 | Clean Code
#9 | BORROWED | m3 | Clean Code
#15 | RETURNED | m2 | Clean Code
-> HTTP 200

$ curl "http://localhost:8080/api/loans?keyword=HARRY&status=BORROWED"   (tóm tắt: id | status | memberId | book)
count=3
#6 | BORROWED | m2 | Harry Potter and the Prisoner of Azkaban
#10 | BORROWED | m3 | Harry Potter and the Chamber of Secrets
#20 | BORROWED | m5 | Harry Potter and the Prisoner of Azkaban
-> HTTP 200

$ curl "http://localhost:8080/api/loans?keyword=%20%20%20"   (tóm tắt: id | status | memberId | book)
count=20
$ curl "http://localhost:8080/api/loans?memberId=3&status=BORROWED"   (tóm tắt: id | status | memberId | book)
count=2
#9 | BORROWED | m3 | Clean Code
#10 | BORROWED | m3 | Harry Potter and the Chamber of Secrets
-> HTTP 200

$ curl "http://localhost:8080/api/loans?memberId=1&keyword=harry"   (tóm tắt: id | status | memberId | book)
count=2
#1 | RESERVED | m1 | Harry Potter and the Chamber of Secrets
#13 | RETURNED | m1 | Harry Potter and the Chamber of Secrets
-> HTTP 200

$ curl -X GET "http://localhost:8080/api/loans?memberId=abc"
{"error":"memberId must be a positive whole number"}
-> HTTP 400

$ curl -X GET "http://localhost:8080/api/loans?memberId=0"
{"error":"memberId must be a positive whole number"}
-> HTTP 400

$ curl -X GET "http://localhost:8080/api/loans?memberId=-1"
{"error":"memberId must be a positive whole number"}
-> HTTP 400

$ curl -X GET "http://localhost:8080/api/loans?memberId=99"
{"error":"Member not found"}
-> HTTP 404

$ curl -X POST "http://localhost:8080/api/loans/4/pickup"
{"loan":{"id":4,"book":{"id":4,"title":"Sapiens: A Brief History of Humankind","author":"Yuval Noah Harari","price":240000,"dailyFine":8000},"member":{"id":4,"fullName":"Tran Duc Huy","points":25},"borrowDate":"2026-12-20","dueDate":"2027-01-03","status":"BORROWED","renewalCount":0,"renewedDays":0,"renewalFine":0,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null}}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/1/pickup"
{"loan":{"id":1,"book":{"id":3,"title":"Harry Potter and the Chamber of Secrets","author":"J.K. Rowling","price":150000,"dailyFine":5000},"member":{"id":1,"fullName":"Nguyen Thu Trang","points":40},"borrowDate":"2026-12-22","dueDate":"2027-01-05","status":"BORROWED","renewalCount":0,"renewedDays":0,"renewalFine":0,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null}}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/2/pickup"
{"error":"Pick-up date has not come yet (from 2026-12-24)"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/3/pickup"
{"error":"Hold period expired on 2026-12-20"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/5/pickup"
{"error":"Only RESERVED loans can be picked up (current status: BORROWED)"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/999/pickup"
{"error":"Loan not found"}
-> HTTP 404
```

Thao tác trên giao diện (http://localhost:5173, Edge headless điều khiển qua DevTools Protocol: đổi ô chọn, gõ ô tìm, bấm nút thật; đầu ra là chữ đọc từ trang):

```text
Ngày hệ thống: 2026-12-22 | số dòng: 20

### 4.1 Lọc: thành viên = Pham Bao Ngoc + trạng thái Đang mượn + từ khoá '  HARRY '
10 Harry Potter and the Chamber of Secrets (Pham Bao Ngoc)

### Xoá bộ lọc
số dòng: 20 filters="","","","2026-12-01","2026-12-22"

### 4.1 Bấm 'Nhận sách' phiếu #4
Phiếu #4: đã nhận sách, hạn trả 2027-01-03
4 | Sapiens: A Brief History of Humankind | Tran Duc Huy | 2026-12-20 | 2027-01-03 | 0 lần / 0 ngày | 0 VND | – | – | Đang mượn

### 4.1 Bấm 'Nhận sách' phiếu #3 (hết hạn giữ)
Hold period expired on 2026-12-20
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Gia hạn và lịch sử)

Ghi các ca: gia hạn phiếu chưa quá hạn, phiếu quá hạn 1–3 ngày, quá hạn 4–5 ngày, quá hạn trên 5 ngày, vượt hạn mức 10 ngày của thành viên, gia hạn lần 3, `extraDays` sai, xem lịch sử.

Tiếp nối trên cùng CSDL của mục 2 (#1, #4 đã được nhận sách). Dữ liệu mẫu không có phiếu nào quá hạn 4–5 ngày nên thêm 2 phiếu thử bằng SQL (lệnh ghi ngay bên dưới).
Công thức phạt còn được kiểm bằng unit test `LateFineCalculatorTest` (`.\gradlew.bat test`: 4 test + 3 test `ReturnRulesTest`, 0 lỗi).

```text
$ mysql -u root -p booknest_db -e "INSERT INTO loans (id,book_id,member_id,borrow_date,due_date,status) VALUES (21,4,4,'2026-12-03','2026-12-17','BORROWED'),(22,4,2,'2026-12-04','2026-12-18','BORROWED')"
(OK: #21 hạn 12-17 = quá hạn 5 ngày; #22 hạn 12-18 = quá hạn 4 ngày; sách 4 phạt ngày 8.000)

$ curl -X POST "http://localhost:8080/api/loans/5/renew" -H 'Content-Type: application/json' -d '{"extraDays":3}'
{"loan":{"id":5,"book":{"id":2,"title":"How to Win Friends and Influence People","author":"Dale Carnegie","price":86000,"dailyFine":3000},"member":{"id":1,"fullName":"Nguyen Thu Trang","points":40},"borrowDate":"2026-12-10","dueDate":"2026-12-27","status":"BORROWED","renewalCount":1,"renewedDays":3,"renewalFine":0,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null},"fine":0,"history":[{"id":1,"oldDueDate":"2026-12-24","newDueDate":"2026-12-27","extraDays":3,"fine":0,"renewedOn":"2026-12-22","loanId":5}]}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/5/renew" -H 'Content-Type: application/json' -d '{"extraDays":2}'
{"loan":{"id":5,"book":{"id":2,"title":"How to Win Friends and Influence People","author":"Dale Carnegie","price":86000,"dailyFine":3000},"member":{"id":1,"fullName":"Nguyen Thu Trang","points":40},"borrowDate":"2026-12-10","dueDate":"2026-12-29","status":"BORROWED","renewalCount":2,"renewedDays":5,"renewalFine":0,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null},"fine":0,"history":[{"id":1,"oldDueDate":"2026-12-24","newDueDate":"2026-12-27","extraDays":3,"fine":0,"renewedOn":"2026-12-22","loanId":5},{"id":2,"oldDueDate":"2026-12-27","newDueDate":"2026-12-29","extraDays":2,"fine":0,"renewedOn":"2026-12-22","loanId":5}]}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/5/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"error":"A loan can be renewed at most 2 times"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/6/renew" -H 'Content-Type: application/json' -d '{"extraDays":7}'
{"loan":{"id":6,"book":{"id":7,"title":"Harry Potter and the Prisoner of Azkaban","author":"J.K. Rowling","price":160000,"dailyFine":5000},"member":{"id":2,"fullName":"Le Minh Khoa","points":15},"borrowDate":"2026-12-05","dueDate":"2026-12-29","status":"BORROWED","renewalCount":1,"renewedDays":7,"renewalFine":15000,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null},"fine":15000,"history":[{"id":3,"oldDueDate":"2026-12-19","newDueDate":"2026-12-29","extraDays":7,"fine":15000,"renewedOn":"2026-12-22","loanId":6}]}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/22/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"loan":{"id":22,"book":{"id":4,"title":"Sapiens: A Brief History of Humankind","author":"Yuval Noah Harari","price":240000,"dailyFine":8000},"member":{"id":2,"fullName":"Le Minh Khoa","points":15},"borrowDate":"2026-12-04","dueDate":"2026-12-23","status":"BORROWED","renewalCount":1,"renewedDays":1,"renewalFine":40000,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null},"fine":40000,"history":[{"id":4,"oldDueDate":"2026-12-18","newDueDate":"2026-12-23","extraDays":1,"fine":40000,"renewedOn":"2026-12-22","loanId":22}]}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/21/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"loan":{"id":21,"book":{"id":4,"title":"Sapiens: A Brief History of Humankind","author":"Yuval Noah Harari","price":240000,"dailyFine":8000},"member":{"id":4,"fullName":"Tran Duc Huy","points":25},"borrowDate":"2026-12-03","dueDate":"2026-12-23","status":"BORROWED","renewalCount":1,"renewedDays":1,"renewalFine":56000,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null},"fine":56000,"history":[{"id":5,"oldDueDate":"2026-12-17","newDueDate":"2026-12-23","extraDays":1,"fine":56000,"renewedOn":"2026-12-22","loanId":21}]}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/7/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"error":"Loan is 7 days overdue (more than 5); it cannot be renewed"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/8/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"error":"Loan is 22 days overdue (more than 5); it cannot be renewed"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/10/renew" -H 'Content-Type: application/json' -d '{"extraDays":4}'
{"error":"Member renewal quota exceeded: already 7 renewed days on BORROWED loans, at most 3 more allowed"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/10/renew" -H 'Content-Type: application/json' -d '{"extraDays":3}'
{"loan":{"id":10,"book":{"id":3,"title":"Harry Potter and the Chamber of Secrets","author":"J.K. Rowling","price":150000,"dailyFine":5000},"member":{"id":3,"fullName":"Pham Bao Ngoc","points":5},"borrowDate":"2026-12-12","dueDate":"2026-12-29","status":"BORROWED","renewalCount":1,"renewedDays":3,"renewalFine":0,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null},"fine":0,"history":[{"id":6,"oldDueDate":"2026-12-26","newDueDate":"2026-12-29","extraDays":3,"fine":0,"renewedOn":"2026-12-22","loanId":10}]}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/9/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"error":"A loan can be renewed at most 2 times"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/2/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"error":"Only BORROWED loans can be renewed (current status: RESERVED)"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/13/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"error":"Only BORROWED loans can be renewed (current status: RETURNED)"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/12/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"error":"Only BORROWED loans can be renewed (current status: CANCELLED)"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/999/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"error":"Loan not found"}
-> HTTP 404

$ curl -X POST "http://localhost:8080/api/loans/20/renew" -H 'Content-Type: application/json' -d '{"extraDays":2.5}'
{"error":"extraDays must be a whole number from 1 to 7"}
-> HTTP 400

$ curl -X POST "http://localhost:8080/api/loans/20/renew" -H 'Content-Type: application/json' -d '{"extraDays":"3"}'
{"error":"extraDays must be a whole number from 1 to 7"}
-> HTTP 400

$ curl -X POST "http://localhost:8080/api/loans/20/renew" -H 'Content-Type: application/json' -d '{"extraDays":"abc"}'
{"error":"extraDays must be a whole number from 1 to 7"}
-> HTTP 400

$ curl -X POST "http://localhost:8080/api/loans/20/renew" -H 'Content-Type: application/json' -d '{"extraDays":0}'
{"error":"extraDays must be a whole number from 1 to 7"}
-> HTTP 400

$ curl -X POST "http://localhost:8080/api/loans/20/renew" -H 'Content-Type: application/json' -d '{"extraDays":8}'
{"error":"extraDays must be a whole number from 1 to 7"}
-> HTTP 400

$ curl -X POST "http://localhost:8080/api/loans/20/renew" -H 'Content-Type: application/json' -d '{}'
{"error":"extraDays must be a whole number from 1 to 7"}
-> HTTP 400

$ curl -X GET "http://localhost:8080/api/loans/5/renewals"
{"history":[{"id":1,"oldDueDate":"2026-12-24","newDueDate":"2026-12-27","extraDays":3,"fine":0,"renewedOn":"2026-12-22","loanId":5},{"id":2,"oldDueDate":"2026-12-27","newDueDate":"2026-12-29","extraDays":2,"fine":0,"renewedOn":"2026-12-22","loanId":5}]}
-> HTTP 200

$ mysql -u root -p booknest_db -e "SELECT * FROM renewal_history"
id	extra_days	fine	new_due_date	old_due_date	renewed_on	loan_id
1	3	0	2026-12-27	2026-12-24	2026-12-22	5
2	2	0	2026-12-29	2026-12-27	2026-12-22	5
3	7	15000	2026-12-29	2026-12-19	2026-12-22	6
4	1	40000	2026-12-23	2026-12-18	2026-12-22	22
5	1	56000	2026-12-23	2026-12-17	2026-12-22	21
6	3	0	2026-12-29	2026-12-26	2026-12-22	10
(dừng backend bằng Ctrl+C rồi chạy lại gradlew bootRun, KHÔNG nạp lại init.sql)
$ curl -X GET "http://localhost:8080/api/loans/6/renewals"
{"history":[{"id":3,"oldDueDate":"2026-12-19","newDueDate":"2026-12-29","extraDays":7,"fine":15000,"renewedOn":"2026-12-22","loanId":6}]}
-> HTTP 200
```

Thao tác trên giao diện:

```text
### 4.2Phiếu #6: nhập 7 ngày, bấm 'Gia hạn'

### 
Phiếu #6: gia hạn 7 ngày, hạn mới 2026-12-29, phạt lần này 15.000 VND
6 | Harry Potter and the Prisoner of Azkaban | Le Minh Khoa | 2026-12-05 | 2026-12-29 | 1 lần / 7 ngày | 15.000 VND | – | – | Đang mượn

### 4.2 Phiếu #10: nhập 4 ngày, bấm 'Gia hạn' (vượt hạn mức)

### 
Member renewal quota exceeded: already 7 renewed days on BORROWED loans, at most 3 more allowed

### 4.2 Bấm 'Lịch sử' phiếu #6
Lịch sử gia hạn phiếu #6
Lần	Ngày thực hiện	Hạn cũ	Hạn mới	Số ngày thêm	Phạt
1	2026-12-22	2026-12-19	2026-12-29	7	15.000 VND
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Trả sách và báo cáo)

Ghi các ca: trả đúng hạn (cộng điểm), trả trễ 1–3 ngày, trả trễ từ 4 ngày, phạt chạm trần giá sách, điểm về 0, `condition` sai, trả phiếu chưa nhận sách, trả sách hỏng nhẹ (theo quyết định của bạn), báo cáo một khoảng ngày, báo cáo sai tham số.

Dừng backend, nạp lại `init.sql`, chạy lại backend rồi chạy các lệnh sau. Đối chiếu:
#7 trễ 7 ngày: 3×3.000 + 4×6.000 = 33.000, TV5 có 8 điểm → 0 (pointsChange −8) · #20 đúng hạn → +10 ·
#6 trễ 3 ngày: 3×5.000 = 15.000, điểm 0 · #8 trễ 22 ngày: 123.000 → trần 79.000, −10 ·
#11 MINOR_DAMAGE: phí hỏng 24.000, điểm 0, không cộng vào tổng phạt báo cáo (TV5 ngày 12-22: 33.000).

```text
$ curl -X GET "http://localhost:8080/api/reports/members?from=2026-12-01&to=2026-12-21"
{"from":"2026-12-01","to":"2026-12-21","rows":[{"memberId":1,"fullName":"Nguyen Thu Trang","returnedCount":1,"lateCount":0,"totalFine":0},{"memberId":2,"fullName":"Le Minh Khoa","returnedCount":1,"lateCount":1,"totalFine":70000},{"memberId":3,"fullName":"Pham Bao Ngoc","returnedCount":1,"lateCount":1,"totalFine":56000},{"memberId":4,"fullName":"Tran Duc Huy","returnedCount":1,"lateCount":1,"totalFine":10000}]}
-> HTTP 200

$ curl -X GET "http://localhost:8080/api/members"
{"members":[{"id":1,"fullName":"Nguyen Thu Trang","points":40},{"id":2,"fullName":"Le Minh Khoa","points":15},{"id":3,"fullName":"Pham Bao Ngoc","points":5},{"id":4,"fullName":"Tran Duc Huy","points":25},{"id":5,"fullName":"Vo Thanh Tam","points":8}]}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/7/return" -H 'Content-Type: application/json' -d '{"condition":"GOOD"}'
{"loan":{"id":7,"book":{"id":6,"title":"The Little Prince","author":"Antoine de Saint-Exupery","price":45000,"dailyFine":3000},"member":{"id":5,"fullName":"Vo Thanh Tam","points":0},"borrowDate":"2026-12-01","dueDate":"2026-12-15","status":"RETURNED","renewalCount":0,"renewedDays":0,"renewalFine":0,"lateFine":33000,"damageFee":0,"pointsChange":-8,"returnCondition":"GOOD","returnedDate":"2026-12-22"}}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/20/return"
{"loan":{"id":20,"book":{"id":7,"title":"Harry Potter and the Prisoner of Azkaban","author":"J.K. Rowling","price":160000,"dailyFine":5000},"member":{"id":5,"fullName":"Vo Thanh Tam","points":10},"borrowDate":"2026-12-08","dueDate":"2026-12-22","status":"RETURNED","renewalCount":0,"renewedDays":0,"renewalFine":0,"lateFine":0,"damageFee":0,"pointsChange":10,"returnCondition":"GOOD","returnedDate":"2026-12-22"}}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/6/return" -H 'Content-Type: application/json' -d '{"condition":"GOOD"}'
{"loan":{"id":6,"book":{"id":7,"title":"Harry Potter and the Prisoner of Azkaban","author":"J.K. Rowling","price":160000,"dailyFine":5000},"member":{"id":2,"fullName":"Le Minh Khoa","points":15},"borrowDate":"2026-12-05","dueDate":"2026-12-19","status":"RETURNED","renewalCount":0,"renewedDays":0,"renewalFine":0,"lateFine":15000,"damageFee":0,"pointsChange":0,"returnCondition":"GOOD","returnedDate":"2026-12-22"}}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/8/return" -H 'Content-Type: application/json' -d '{}'
{"loan":{"id":8,"book":{"id":1,"title":"The Alchemist","author":"Paulo Coelho","price":79000,"dailyFine":3000},"member":{"id":4,"fullName":"Tran Duc Huy","points":15},"borrowDate":"2026-11-16","dueDate":"2026-11-30","status":"RETURNED","renewalCount":0,"renewedDays":0,"renewalFine":0,"lateFine":79000,"damageFee":0,"pointsChange":-10,"returnCondition":"GOOD","returnedDate":"2026-12-22"}}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/11/return" -H 'Content-Type: application/json' -d '{"condition":"MINOR_DAMAGE"}'
{"loan":{"id":11,"book":{"id":4,"title":"Sapiens: A Brief History of Humankind","author":"Yuval Noah Harari","price":240000,"dailyFine":8000},"member":{"id":5,"fullName":"Vo Thanh Tam","points":10},"borrowDate":"2026-12-14","dueDate":"2026-12-28","status":"RETURNED","renewalCount":0,"renewedDays":0,"renewalFine":0,"lateFine":0,"damageFee":24000,"pointsChange":0,"returnCondition":"MINOR_DAMAGE","returnedDate":"2026-12-22"}}
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans/10/return" -H 'Content-Type: application/json' -d '{"condition":"BROKEN"}'
{"error":"condition must be GOOD or MINOR_DAMAGE"}
-> HTTP 400

$ curl -X POST "http://localhost:8080/api/loans/10/return" -H 'Content-Type: application/json' -d '{"condition":"good"}'
{"error":"condition must be GOOD or MINOR_DAMAGE"}
-> HTTP 400

$ curl -X POST "http://localhost:8080/api/loans/1/return"
{"error":"Only BORROWED loans can be returned (current status: RESERVED)"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/13/return"
{"error":"Only BORROWED loans can be returned (current status: RETURNED)"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/999/return"
{"error":"Loan not found"}
-> HTTP 404

$ curl -X POST "http://localhost:8080/api/loans/8/renew" -H 'Content-Type: application/json' -d '{"extraDays":1}'
{"error":"Only BORROWED loans can be renewed (current status: RETURNED)"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans/8/pickup"
{"error":"Only RESERVED loans can be picked up (current status: RETURNED)"}
-> HTTP 409

$ curl -X GET "http://localhost:8080/api/members"
{"members":[{"id":1,"fullName":"Nguyen Thu Trang","points":40},{"id":2,"fullName":"Le Minh Khoa","points":15},{"id":3,"fullName":"Pham Bao Ngoc","points":5},{"id":4,"fullName":"Tran Duc Huy","points":15},{"id":5,"fullName":"Vo Thanh Tam","points":10}]}
-> HTTP 200

$ curl -X GET "http://localhost:8080/api/reports/members?from=2026-12-01&to=2026-12-22"
{"from":"2026-12-01","to":"2026-12-22","rows":[{"memberId":1,"fullName":"Nguyen Thu Trang","returnedCount":1,"lateCount":0,"totalFine":0},{"memberId":2,"fullName":"Le Minh Khoa","returnedCount":2,"lateCount":2,"totalFine":85000},{"memberId":3,"fullName":"Pham Bao Ngoc","returnedCount":1,"lateCount":1,"totalFine":56000},{"memberId":4,"fullName":"Tran Duc Huy","returnedCount":2,"lateCount":2,"totalFine":89000},{"memberId":5,"fullName":"Vo Thanh Tam","returnedCount":3,"lateCount":1,"totalFine":33000}]}
-> HTTP 200

$ curl -X GET "http://localhost:8080/api/reports/members?from=2026-12-22&to=2026-12-22"
{"from":"2026-12-22","to":"2026-12-22","rows":[{"memberId":2,"fullName":"Le Minh Khoa","returnedCount":1,"lateCount":1,"totalFine":15000},{"memberId":4,"fullName":"Tran Duc Huy","returnedCount":1,"lateCount":1,"totalFine":79000},{"memberId":5,"fullName":"Vo Thanh Tam","returnedCount":3,"lateCount":1,"totalFine":33000}]}
-> HTTP 200

$ curl -X GET "http://localhost:8080/api/reports/members?from=2026-12-01"
{"error":"to must be a valid YYYY-MM-DD date"}
-> HTTP 400

$ curl -X GET "http://localhost:8080/api/reports/members?to=2026-12-22"
{"error":"from must be a valid YYYY-MM-DD date"}
-> HTTP 400

$ curl -X GET "http://localhost:8080/api/reports/members?from=2026-02-30&to=2026-12-22"
{"error":"from is not a valid calendar date"}
-> HTTP 400

$ curl -X GET "http://localhost:8080/api/reports/members?from=2026/12/01&to=2026-12-22"
{"error":"from must be a valid YYYY-MM-DD date"}
-> HTTP 400

$ curl -X GET "http://localhost:8080/api/reports/members?from=2026-12-22&to=2026-12-01"
{"error":"from must not be after to"}
-> HTTP 400
```

Thao tác trên giao diện (trên CSDL dùng cho phần thử giao diện):

```text
### 4.3Phiếu #11: chọn Hỏng nhẹ, bấm 'Trả sách'

### 
Phiếu #11: đã trả (Hỏng nhẹ), phạt trễ 0 VND, phí hỏng 24.000 VND, điểm 0
11 | Sapiens: A Brief History of Humankind | Vo Thanh Tam | 2026-12-14 | 2026-12-28 | 0 lần / 0 ngày | 0 VND | 24.000 VND | 0 | Đã trảtrả 2026-12-22

### 4.3 Phiếu #7: bấm 'Trả sách' (Bình thường)
Phiếu #7: đã trả (Bình thường), phạt trễ 33.000 VND, phí hỏng 0 VND, điểm -8
7 | The Little Prince | Vo Thanh Tam | 2026-12-01 | 2026-12-15 | 0 lần / 0 ngày | 33.000 VND | – | -8 | Đã trảtrả 2026-12-22

### 4.3 Báo cáo 2026-12-01 .. 2026-12-22, bấm 'Xem báo cáo'

### 
Mã TV	Thành viên	Số phiếu đã trả	Số phiếu trả trễ	Tổng phạt
1	Nguyen Thu Trang	1	0	0 VND
2	Le Minh Khoa	1	1	70.000 VND
3	Pham Bao Ngoc	1	1	56.000 VND
4	Tran Duc Huy	1	1	10.000 VND
5	Vo Thanh Tam	2	1	33.000 VND

### 4.3 Báo cáo from > to

### 
from must not be after to

### F5: tải lại trang, mở lại lịch sử #6
4 | Sapiens: A Brief History of Humankind | Tran Duc Huy | 2026-12-20 | 2027-01-03 | 0 lần / 0 ngày | 0 VND | – | – | Đang mượn
6 | Harry Potter and the Prisoner of Azkaban | Le Minh Khoa | 2026-12-05 | 2026-12-29 | 1 lần / 7 ngày | 15.000 VND | – | – | Đang mượn
11 | Sapiens: A Brief History of Humankind | Vo Thanh Tam | 2026-12-14 | 2026-12-28 | 0 lần / 0 ngày | 0 VND | 24.000 VND | 0 | Đã trảtrả 2026-12-22
Lịch sử gia hạn phiếu #6
Lần	Ngày thực hiện	Hạn cũ	Hạn mới	Số ngày thêm	Phạt
1	2026-12-22	2026-12-19	2026-12-29	7	15.000 VND

### Console errors/warnings: 
log.error: Failed to load resource: the server responded with a status of 409 (Conflict) http://localhost:5173/api/loans/3/pickup
log.error: Failed to load resource: the server responded with a status of 409 (Conflict) http://localhost:5173/api/loans/10/renew
log.error: Failed to load resource: the server responded with a status of 400 (Bad Request) http://localhost:5173/api/reports/members?from=2026-12-22&to=2026-12-01
```

Hồi quy chức năng có sẵn (lọc trạng thái, tạo phiếu, giới hạn 3 phiếu đang giữ):

```text
$ curl "http://localhost:8080/api/loans?status=CANCELLED"   (tóm tắt: id | status | memberId | book)
count=2
#12 | CANCELLED | m2 | How to Win Friends and Influence People
#18 | CANCELLED | m4 | How to Win Friends and Influence People
-> HTTP 200

$ curl -X POST "http://localhost:8080/api/loans" -H 'Content-Type: application/json' -d '{"memberId":3,"bookId":2,"borrowDate":"2026-12-24"}'
{"error":"A member holds at most 3 loans (RESERVED or BORROWED)"}
-> HTTP 409

$ curl -X POST "http://localhost:8080/api/loans" -H 'Content-Type: application/json' -d '{"memberId":2,"bookId":1,"borrowDate":"2026-12-24"}'
{"loan":{"id":21,"book":{"id":1,"title":"The Alchemist","author":"Paulo Coelho","price":79000,"dailyFine":3000},"member":{"id":2,"fullName":"Le Minh Khoa","points":15},"borrowDate":"2026-12-24","dueDate":"2027-01-07","status":"RESERVED","renewalCount":0,"renewedDays":0,"renewalFine":0,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null}}
-> HTTP 201

$ curl -X POST "http://localhost:8080/api/loans" -H 'Content-Type: application/json' -d '{"memberId":2,"bookId":3,"borrowDate":"2026-12-25"}'
{"loan":{"id":22,"book":{"id":3,"title":"Harry Potter and the Chamber of Secrets","author":"J.K. Rowling","price":150000,"dailyFine":5000},"member":{"id":2,"fullName":"Le Minh Khoa","points":15},"borrowDate":"2026-12-25","dueDate":"2027-01-08","status":"RESERVED","renewalCount":0,"renewedDays":0,"renewalFine":0,"lateFine":0,"damageFee":0,"pointsChange":0,"returnCondition":null,"returnedDate":null}}
-> HTTP 201

$ curl -X POST "http://localhost:8080/api/loans" -H 'Content-Type: application/json' -d '{"memberId":2,"bookId":4,"borrowDate":"2026-12-26"}'
{"error":"A member holds at most 3 loans (RESERVED or BORROWED)"}
-> HTTP 409
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | `LoanService.renewLoan` (diff dòng 286–293): sau `Loan loan = findLoan(loanId);` đi thẳng tới kiểm quá hạn/số lần gia hạn, **không kiểm `loan.getStatus() != BORROWED`**. | Gia hạn được phiếu không ở trạng thái BORROWED, trái mục 4.2 (phải 409). VD `POST /api/loans/1/renew {"extraDays":3}` với #1 RESERVED (hạn 2027-01-05) → 200, hạn thành 2027-01-08, renewal_count = 1, ghi lịch sử. #12 CANCELLED (hạn 12-29) cũng gia hạn được. #13 RETURNED chỉ bị chặn "nhờ" quá hạn 18 ngày, sai lý do. | Ngay sau `findLoan` thêm: `if (loan.getStatus() != LoanStatus.BORROWED) throw new ApiException(HttpStatus.CONFLICT, "Only BORROWED loans can be renewed");` (đặt sau kiểm 400 của extraDays, trước các kiểm 409 khác). |
| 2 | `if (usedDays + extraDays >= MEMBER_RENEWAL_DAY_QUOTA)` (diff dòng 299). | Đề cho tổng **không vượt quá** 10 ngày, tức đúng bằng 10 vẫn hợp lệ; mã dùng `>=` nên chặn cả trường hợp bằng 10. VD thành viên 3 có #9 đã gia hạn 7 ngày: `POST /api/loans/10/renew {"extraDays":3}` → 7 + 3 = 10 → mã trả 409, trong khi đề nói #10 "chỉ thêm được tối đa 3 ngày" (phải 200, hạn 12-26 → 12-29). | Đổi thành `if (usedDays + extraDays > MEMBER_RENEWAL_DAY_QUOTA)`. |
| 3 | `log.setOldDueDate(loan.getDueDate());` (diff dòng 314) chạy **sau** `loan.setDueDate(newDueDate);` (dòng 306). | Lịch sử ghi sai hạn trả cũ: `old_due_date` luôn bằng `new_due_date`. VD gia hạn #5 (hạn 12-24) thêm 3 ngày → dòng `renewal_logs` có old_due_date = 2026-12-27, new_due_date = 2026-12-27 (đúng phải là 12-24 → 12-27); thủ thư không biết hạn cũ, mục "lịch sử gồm hạn trả cũ" bị sai. | Dùng biến đã lưu trước khi cập nhật: `log.setOldDueDate(oldDueDate);` (biến `oldDueDate` đã có ở dòng 288). |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
(Đo tại commit 2353744, trước commit cuối; commit cuối chỉ điền mục 6 này của submission.md.)

$ git log --oneline
2353744 docs: submission with real run evidence and review of sample-agent.diff
4891d90 feat(ui): member filter, pick-up/renew/return actions, renewal history and member report
58a86e5 feat(4.3): return loans with points and MINOR_DAMAGE fee, per-member report
d23021a feat(4.2): renew loans with late fine, member quota and renewal_history table
d385c57 fix(4.1): case-insensitive trimmed keyword search, memberId filter, pick-up endpoint
082abc3 docs: add agent conventions, spec and plan
10bac99 chore: initial starter-kit (unmodified)

$ git diff --stat 10bac99 HEAD
 .gitignore                                         |   7 +
 AGENTS.md                                          |  49 +++
 .../com/booknest/controller/LoanController.java    |  33 +-
 .../com/booknest/controller/ReportController.java  |  25 ++
 .../java/com/booknest/dto/MemberReportRow.java     |  10 +
 .../booknest/exception/GlobalExceptionHandler.java |  12 +
 .../java/com/booknest/model/RenewalHistory.java    |  59 +++
 .../java/com/booknest/model/ReturnCondition.java   |   7 +
 .../com/booknest/repository/LoanRepository.java    |   5 +
 .../repository/RenewalHistoryRepository.java       |   9 +
 .../java/com/booknest/service/LoanService.java     | 244 +++++++++++-
 .../booknest/service/LateFineCalculatorTest.java   |  33 ++
 .../java/com/booknest/service/ReturnRulesTest.java |  31 ++
 booknest-library/frontend/index.html               |   1 +
 booknest-library/frontend/src/App.jsx              | 249 +++++++++++-
 booknest-library/frontend/src/api/loansApi.js      |  34 +-
 booknest-library/frontend/src/styles.css           |  10 +-
 docs/plan.md                                       |  21 +
 docs/spec.md                                       | 161 ++++++++
 submission.md                                      | 431 ++++++++++++++++++++-
 20 files changed, 1390 insertions(+), 41 deletions(-)

$ git status
On branch main
nothing to commit, working tree clean

$ git ls-files | grep -E "(^|/)\.env$|node_modules|/build/|\.gradle/|dist/"   (không có dòng nào = không commit bí mật/thư mục build)
(rỗng)

$ cd booknest-library/frontend && npm run build

> booknest-frontend@1.0.0 build
> vite build

vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.46 kB │ gzip:  0.30 kB
dist/assets/index-Ncn0KMpK.css    1.31 kB │ gzip:  0.59 kB
dist/assets/index-1_ipZWZ7.js   151.67 kB │ gzip: 48.82 kB
✓ built in 595ms
```

Nhận xét phạm vi: chỉ sửa/thêm tệp trong `backend/src` (controller, service, model, repository, dto, exception handler, 2 unit test), `frontend/src` + `frontend/index.html` (chỉ thêm favicon rỗng để Console không báo 404), cùng tài liệu `AGENTS.md`, `docs/`, `submission.md`, `.gitignore` gốc. Không sửa `database/init.sql`, `.env.example`, `build.gradle`, `vite.config.js`, `sample-agent.diff`; `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/` không có trong repository.
