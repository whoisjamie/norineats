import type { AdminOrderNote, CashLedger, DailyOpsReport, Driver, DriverCashSummary, Order, Restaurant, SupportTicket } from "./types";

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080";
type ApiResponse<T> = { data: T };

let token = localStorage.getItem("ne_admin_token");

async function request<T>(path: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.headers ?? {})
    }
  });
  if (!response.ok) {
    const body = await response.json().catch(() => null);
    throw new Error(body?.error?.message ?? `Request failed: ${response.status}`);
  }
  const body = (await response.json()) as ApiResponse<T>;
  return body.data;
}

export const api = {
  async login(username: string, password: string) {
    const data = await request<{ token: string }>("/api/admin/auth/login", {
      method: "POST",
      body: JSON.stringify({ username, password })
    });
    token = data.token;
    localStorage.setItem("ne_admin_token", token);
  },
  logout() {
    token = null;
    localStorage.removeItem("ne_admin_token");
  },
  hasToken: () => Boolean(token),
  orders: (status?: string) => request<Order[]>(`/api/admin/orders${status ? `?status=${status}` : ""}`),
  order: (id: string) => request<Order>(`/api/admin/orders/${id}`),
  updateStatus: (id: string, status: string, note?: string) =>
    request<Order>(`/api/admin/orders/${id}/status`, { method: "PATCH", body: JSON.stringify({ status, note }) }),
  assignDriver: (id: string, driverId: string) =>
    request<Order>(`/api/admin/orders/${id}/assign-driver`, { method: "POST", body: JSON.stringify({ driverId }) }),
  orderCashLedger: (id: string) => request<CashLedger[]>(`/api/admin/orders/${id}/cash-ledger`),
  orderNotes: (id: string) => request<AdminOrderNote[]>(`/api/admin/orders/${id}/notes`),
  addOrderNote: (id: string, note: string, noteType = "CORRECTION") =>
    request<AdminOrderNote>(`/api/admin/orders/${id}/notes`, { method: "POST", body: JSON.stringify({ noteType, note }) }),
  drivers: () => request<Driver[]>("/api/admin/drivers"),
  driverCashSummary: () => request<DriverCashSummary[]>("/api/admin/drivers/cash-summary"),
  restaurants: () => request<Restaurant[]>("/api/admin/restaurants"),
  dailyReport: (date?: string) => request<DailyOpsReport>(`/api/admin/reports/daily${date ? `?date=${date}` : ""}`),
  supportTickets: () => request<SupportTicket[]>("/api/admin/support/tickets"),
  telegramLogs: () => request<{ message: string }>("/api/admin/telegram/logs")
};
