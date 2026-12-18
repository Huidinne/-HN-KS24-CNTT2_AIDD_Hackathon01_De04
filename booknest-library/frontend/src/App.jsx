import { Fragment, useEffect, useRef, useState } from "react";
import {
  createLoan,
  fetchBooks,
  fetchHealth,
  fetchLoans,
  fetchMemberReport,
  fetchMembers,
  fetchRenewalHistory,
  pickUpLoan,
  renewLoan,
  returnLoan,
} from "./api/loansApi";

const INITIAL_FORM = {
  memberId: "1",
  bookId: "1",
  borrowDate: "2026-12-24",
};

const STATUS_LABELS = {
  RESERVED: "Đã đặt",
  BORROWED: "Đang mượn",
  RETURNED: "Đã trả",
  CANCELLED: "Đã huỷ",
};

const CONDITION_LABELS = {
  GOOD: "Bình thường",
  MINOR_DAMAGE: "Hỏng nhẹ",
};

const money = (value) => `${Number(value || 0).toLocaleString("vi-VN")} VND`;
const signed = (value) => (value > 0 ? `+${value}` : `${value}`);

export default function App() {
  const [today, setToday] = useState("...");
  const [books, setBooks] = useState([]);
  const [members, setMembers] = useState([]);
  const [loans, setLoans] = useState([]);
  const [form, setForm] = useState(INITIAL_FORM);
  const [filters, setFilters] = useState({ status: "", keyword: "", memberId: "" });
  const [banner, setBanner] = useState(null);
  const [extraDaysByLoan, setExtraDaysByLoan] = useState({});
  const [conditionByLoan, setConditionByLoan] = useState({});
  const [openHistoryLoanId, setOpenHistoryLoanId] = useState(null);
  const [history, setHistory] = useState([]);
  const [reportRange, setReportRange] = useState({ from: "", to: "" });
  const [report, setReport] = useState(null);

  // Latest filters and request number: quick successive changes must not use stale filters,
  // and a slow older response must not overwrite the result of a newer request.
  const filtersRef = useRef(filters);
  const requestSeqRef = useRef(0);

  async function refreshList(nextFilters = filtersRef.current) {
    const requestSeq = ++requestSeqRef.current;
    try {
      const [healthData, loansData, membersData] = await Promise.all([
        fetchHealth(),
        fetchLoans(nextFilters),
        fetchMembers(),
      ]);
      if (requestSeq !== requestSeqRef.current) {
        return healthData.today;
      }
      setToday(healthData.today);
      setLoans(loansData.loans);
      setMembers(membersData.members);
      return healthData.today;
    } catch (err) {
      setBanner({ type: "err", text: err.message });
      return null;
    }
  }

  useEffect(() => {
    refreshList().then((systemToday) => {
      if (systemToday) {
        // Default report range: first day of the system month .. system today (no hard-coded dates).
        setReportRange({ from: `${systemToday.slice(0, 8)}01`, to: systemToday });
      }
    });
    fetchBooks()
      .then((data) => setBooks(data.books))
      .catch((err) => setBanner({ type: "err", text: err.message }));
  }, []);

  async function handleCreate(event) {
    event.preventDefault();
    try {
      const data = await createLoan({ ...form, memberId: Number(form.memberId), bookId: Number(form.bookId) });
      setBanner({ type: "ok", text: `Đã tạo phiếu mượn #${data.loan.id}, hạn trả ${data.loan.dueDate}` });
      setForm(INITIAL_FORM);
      await refreshList();
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function changeFilter(field, value) {
    const next = { ...filtersRef.current, [field]: value };
    filtersRef.current = next;
    setFilters(next);
    refreshList(next);
  }

  async function loadHistory(loanId) {
    const data = await fetchRenewalHistory(loanId);
    setHistory(data.history);
  }

  async function toggleHistory(loanId) {
    if (openHistoryLoanId === loanId) {
      setOpenHistoryLoanId(null);
      return;
    }
    try {
      await loadHistory(loanId);
      setOpenHistoryLoanId(loanId);
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  async function runAction(action, successText) {
    try {
      const data = await action();
      setBanner({ type: "ok", text: successText(data) });
      await refreshList();
      if (openHistoryLoanId !== null) {
        await loadHistory(openHistoryLoanId);
      }
    } catch (err) {
      setBanner({ type: "err", text: err.message });
    }
  }

  function handlePickUp(loan) {
    runAction(() => pickUpLoan(loan.id), (data) => `Phiếu #${data.loan.id}: đã nhận sách, hạn trả ${data.loan.dueDate}`);
  }

  function handleRenew(loan) {
    const extraDays = Number(extraDaysByLoan[loan.id] ?? 1);
    runAction(
      () => renewLoan(loan.id, extraDays),
      (data) => `Phiếu #${data.loan.id}: gia hạn ${extraDays} ngày, hạn mới ${data.loan.dueDate}, phạt lần này ${money(data.fine)}`
    );
  }

  function handleReturn(loan) {
    const condition = conditionByLoan[loan.id] ?? "GOOD";
    runAction(
      () => returnLoan(loan.id, condition),
      (data) =>
        `Phiếu #${data.loan.id}: đã trả (${CONDITION_LABELS[data.loan.returnCondition]}), phạt trễ ${money(data.loan.lateFine)}, ` +
        `phí hỏng ${money(data.loan.damageFee)}, điểm ${signed(data.loan.pointsChange)}`
    );
  }

  async function handleReport(event) {
    event.preventDefault();
    try {
      const data = await fetchMemberReport(reportRange.from, reportRange.to);
      setReport(data);
    } catch (err) {
      setReport(null);
      setBanner({ type: "err", text: err.message });
    }
  }

  return (
    <div>
      <h1>BookNest</h1>
      <div className="meta">Quản lý mượn sách thư viện · Ngày hệ thống: {today}</div>

      {banner && <div className={`banner ${banner.type}`}>{banner.text}</div>}

      <div className="card">
        <h3>Tạo phiếu mượn (đặt giữ sách)</h3>
        <form className="form-grid" onSubmit={handleCreate}>
          <select value={form.memberId} onChange={(e) => setForm({ ...form, memberId: e.target.value })}>
            {members.map((member) => (
              <option key={member.id} value={member.id}>
                {member.fullName} ({member.points} điểm)
              </option>
            ))}
          </select>
          <select value={form.bookId} onChange={(e) => setForm({ ...form, bookId: e.target.value })}>
            {books.map((book) => (
              <option key={book.id} value={book.id}>
                {book.title}
              </option>
            ))}
          </select>
          <label>
            Ngày hẹn lấy <input type="date" value={form.borrowDate} onChange={(e) => setForm({ ...form, borrowDate: e.target.value })} />
          </label>
          <button type="submit">Tạo phiếu</button>
        </form>
      </div>

      <div className="card">
        <div className="filter-row">
          <select value={filters.status} onChange={(e) => changeFilter("status", e.target.value)}>
            <option value="">Tất cả trạng thái</option>
            {Object.entries(STATUS_LABELS).map(([value, label]) => (
              <option key={value} value={value}>{label}</option>
            ))}
          </select>
          <select aria-label="Lọc theo thành viên" value={filters.memberId} onChange={(e) => changeFilter("memberId", e.target.value)}>
            <option value="">Tất cả thành viên</option>
            {members.map((member) => (
              <option key={member.id} value={member.id}>{member.fullName}</option>
            ))}
          </select>
          <input
            placeholder="Tìm theo tên sách"
            value={filters.keyword}
            onChange={(e) => changeFilter("keyword", e.target.value)}
          />
        </div>
        <table>
          <thead>
            <tr>
              <th>ID</th><th>Sách</th><th>Thành viên</th><th>Ngày mượn</th><th>Hạn trả</th><th>Gia hạn</th>
              <th>Phạt</th><th>Phí hỏng</th><th>Điểm</th><th>Trạng thái</th><th>Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {loans.map((loan) => (
              <Fragment key={loan.id}>
                <tr>
                  <td>{loan.id}</td>
                  <td>{loan.book?.title}</td>
                  <td>{loan.member?.fullName}</td>
                  <td>{loan.borrowDate}</td>
                  <td>{loan.dueDate}</td>
                  <td>{loan.renewalCount} lần / {loan.renewedDays} ngày</td>
                  <td>{money(loan.renewalFine + loan.lateFine)}</td>
                  <td>{loan.damageFee ? money(loan.damageFee) : "–"}</td>
                  <td>{loan.status === "RETURNED" ? signed(loan.pointsChange) : "–"}</td>
                  <td>
                    {STATUS_LABELS[loan.status] || loan.status}
                    {loan.returnedDate && <div className="sub">trả {loan.returnedDate}</div>}
                  </td>
                  <td className="actions">
                    {loan.status === "RESERVED" && (
                      <button type="button" onClick={() => handlePickUp(loan)}>Nhận sách</button>
                    )}
                    {loan.status === "BORROWED" && (
                      <>
                        <span className="inline">
                          <input
                            className="days"
                            type="number"
                            min="1"
                            max="7"
                            aria-label={`Số ngày gia hạn phiếu ${loan.id}`}
                            value={extraDaysByLoan[loan.id] ?? "1"}
                            onChange={(e) => setExtraDaysByLoan((days) => ({ ...days, [loan.id]: e.target.value }))}
                          />
                          <button type="button" onClick={() => handleRenew(loan)}>Gia hạn</button>
                        </span>
                        <span className="inline">
                          <select
                            aria-label={`Tình trạng sách phiếu ${loan.id}`}
                            value={conditionByLoan[loan.id] ?? "GOOD"}
                            onChange={(e) => setConditionByLoan((conditions) => ({ ...conditions, [loan.id]: e.target.value }))}
                          >
                            {Object.entries(CONDITION_LABELS).map(([value, label]) => (
                              <option key={value} value={value}>{label}</option>
                            ))}
                          </select>
                          <button type="button" className="warn" onClick={() => handleReturn(loan)}>Trả sách</button>
                        </span>
                      </>
                    )}
                    <button type="button" className="secondary" onClick={() => toggleHistory(loan.id)}>
                      {openHistoryLoanId === loan.id ? "Ẩn lịch sử" : "Lịch sử"}
                    </button>
                  </td>
                </tr>
                {openHistoryLoanId === loan.id && (
                  <tr className="history-row">
                    <td colSpan={11}>
                      <strong>Lịch sử gia hạn phiếu #{loan.id}</strong>
                      {history.length === 0 ? (
                        <div className="sub">Chưa có lần gia hạn nào được ghi.</div>
                      ) : (
                        <table className="inner">
                          <thead>
                            <tr><th>Lần</th><th>Ngày thực hiện</th><th>Hạn cũ</th><th>Hạn mới</th><th>Số ngày thêm</th><th>Phạt</th></tr>
                          </thead>
                          <tbody>
                            {history.map((entry, index) => (
                              <tr key={entry.id}>
                                <td>{index + 1}</td>
                                <td>{entry.renewedOn}</td>
                                <td>{entry.oldDueDate}</td>
                                <td>{entry.newDueDate}</td>
                                <td>{entry.extraDays}</td>
                                <td>{money(entry.fine)}</td>
                              </tr>
                            ))}
                          </tbody>
                        </table>
                      )}
                    </td>
                  </tr>
                )}
              </Fragment>
            ))}
          </tbody>
        </table>
      </div>

      <div className="card">
        <h3>Báo cáo trả sách theo thành viên</h3>
        <form className="filter-row" onSubmit={handleReport}>
          <label>
            Từ ngày <input type="date" value={reportRange.from} onChange={(e) => setReportRange((range) => ({ ...range, from: e.target.value }))} />
          </label>
          <label>
            Đến ngày <input type="date" value={reportRange.to} onChange={(e) => setReportRange((range) => ({ ...range, to: e.target.value }))} />
          </label>
          <button type="submit">Xem báo cáo</button>
        </form>
        {report && (
          <table>
            <thead>
              <tr><th>Mã TV</th><th>Thành viên</th><th>Số phiếu đã trả</th><th>Số phiếu trả trễ</th><th>Tổng phạt</th></tr>
            </thead>
            <tbody>
              {report.rows.length === 0 && (
                <tr><td colSpan={5}>Không có phiếu nào được trả từ {report.from} đến {report.to}.</td></tr>
              )}
              {report.rows.map((row) => (
                <tr key={row.memberId}>
                  <td>{row.memberId}</td>
                  <td>{row.fullName}</td>
                  <td>{row.returnedCount}</td>
                  <td>{row.lateCount}</td>
                  <td>{money(row.totalFine)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>
    </div>
  );
}
