import type { Address, Menu, Order, Restaurant, User } from "./types";
import { tg } from "./telegram";

const API_BASE = import.meta.env.VITE_API_BASE_URL ?? "http://localhost:8080";

type ApiResponse<T> = { data: T };

let token: string | null = localStorage.getItem("ne_token");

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

export async function authenticate(): Promise<{ user: User; needsOnboarding: boolean }> {
  const initData = tg?.initData;
  const payload = initData
    ? await request<{ token: string; user: User; needsOnboarding: boolean }>("/api/auth/telegram-miniapp", {
        method: "POST",
        body: JSON.stringify({ initData })
      })
    : await request<{ token: string; user: User; needsOnboarding: boolean }>("/api/auth/dev-telegram", {
        method: "POST",
        body: JSON.stringify({ telegramId: 10001, firstName: "Jamshid", username: "jamshid" })
      });

  token = payload.token;
  localStorage.setItem("ne_token", payload.token);
  return { user: payload.user, needsOnboarding: payload.needsOnboarding };
}

export const api = {
  me: () => request<User>("/api/customer/me"),
  updateProfile: (body: Partial<User>) =>
    request<User>("/api/customer/profile", { method: "PATCH", body: JSON.stringify(body) }),
  addresses: () => request<Address[]>("/api/customer/addresses"),
  createAddress: (body: unknown) =>
    request<Address>("/api/customer/addresses", { method: "POST", body: JSON.stringify(body) }),
  restaurants: () => request<Restaurant[]>("/api/restaurants"),
  menu: (restaurantId: string) => request<Menu>(`/api/restaurants/${restaurantId}/menu`),
  quote: (body: unknown) => request<unknown>("/api/orders/quote", { method: "POST", body: JSON.stringify(body) }),
  createOrder: (body: unknown) => request<Order>("/api/orders", { method: "POST", body: JSON.stringify(body) }),
  orders: () => request<Order[]>("/api/orders"),
  order: (id: string) => request<Order>(`/api/orders/${id}`),
  support: (body: unknown) => request<unknown>("/api/support/tickets", { method: "POST", body: JSON.stringify(body) })
};

