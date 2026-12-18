async function parseResponse(res) {
  const data = await res.json().catch(() => ({}));
  if (!res.ok) {
    throw new Error(data.error || `Request failed (${res.status})`);
  }
  return data;
}

export async function fetchHealth() {
  return parseResponse(await fetch("/api/health"));
}

export async function fetchBooks() {
  return parseResponse(await fetch("/api/books"));
}

export async function fetchMembers() {
  return parseResponse(await fetch("/api/members"));
}

export async function fetchLoans({ status = "", keyword = "", memberId = "" } = {}) {
  const params = new URLSearchParams();
  if (status) params.set("status", status);
  if (keyword) params.set("keyword", keyword);
  if (memberId) params.set("memberId", memberId);
  const query = params.toString();
  return parseResponse(await fetch(`/api/loans${query ? `?${query}` : ""}`));
}

async function postJson(url, payload) {
  return parseResponse(
    await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload ?? {}),
    })
  );
}

export async function createLoan(payload) {
  return postJson("/api/loans", payload);
}

export async function pickUpLoan(loanId) {
  return postJson(`/api/loans/${loanId}/pickup`);
}

export async function renewLoan(loanId, extraDays) {
  return postJson(`/api/loans/${loanId}/renew`, { extraDays });
}

export async function fetchRenewalHistory(loanId) {
  return parseResponse(await fetch(`/api/loans/${loanId}/renewals`));
}

export async function returnLoan(loanId, condition) {
  return postJson(`/api/loans/${loanId}/return`, { condition });
}

export async function fetchMemberReport(from, to) {
  const params = new URLSearchParams({ from, to });
  return parseResponse(await fetch(`/api/reports/members?${params.toString()}`));
}
