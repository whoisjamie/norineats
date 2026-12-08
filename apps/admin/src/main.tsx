import React, { useEffect, useMemo, useState } from "react";
import { createRoot } from "react-dom/client";
import { AlertTriangle, Bike, CheckCircle2, ClipboardList, Clock, Download, FileText, LogOut, RefreshCcw, Search, Store, TicketCheck, WalletCards } from "lucide-react";
import { api } from "./api";
import type { AdminOrderNote, CashLedger, DailyOpsReport, Driver, DriverCashSummary, Order, Restaurant, SupportTicket } from "./types";
import "./styles.css";

const statuses = [
  "ALL",
  "AWAITING_RESTAURANT",
  "PREPARING",
  "READY_FOR_PICKUP",
  "DRIVER_ASSIGNED",
  "ON_THE_WAY",
  "PROBLEM",
  "DELIVERED"
];

const nextStatuses = ["PREPARING", "READY_FOR_PICKUP", "DRIVER_ASSIGNED", "ON_THE_WAY", "NEARBY", "DELIVERED", "PROBLEM", "CANCELLED"];
const formatUzs = (value: number) => `${value.toLocaleString("uz-UZ")} UZS`;
const terminalStatuses = ["DELIVERED", "CANCELLED", "RESTAURANT_REJECTED"];
const restaurantTimeoutMinutes = 10;

function minutesSince(value: string) {
  return Math.floor((Date.now() - new Date(value).getTime()) / 60_000);
}

function hasRestaurantTimeout(order: Order) {
  return order.status === "AWAITING_RESTAURANT" && minutesSince(order.createdAt) >= restaurantTimeoutMinutes;
}

function App() {
  const [authed, setAuthed] = useState(api.hasToken());
  const [orders, setOrders] = useState<Order[]>([]);
  const [selected, setSelected] = useState<Order | null>(null);
  const [drivers, setDrivers] = useState<Driver[]>([]);
  const [driverCash, setDriverCash] = useState<DriverCashSummary[]>([]);
  const [restaurants, setRestaurants] = useState<Restaurant[]>([]);
  const [support, setSupport] = useState<SupportTicket[]>([]);
  const [dailyReport, setDailyReport] = useState<DailyOpsReport | null>(null);
  const [selectedCash, setSelectedCash] = useState<CashLedger[]>([]);
  const [selectedNotes, setSelectedNotes] = useState<AdminOrderNote[]>([]);
  const [status, setStatus] = useState("ALL");
  const [query, setQuery] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [actionBusy, setActionBusy] = useState(false);
  const [lastUpdatedAt, setLastUpdatedAt] = useState<string | null>(null);

  useEffect(() => {
    if (!authed) return;
    void refresh();
    const timer = window.setInterval(refresh, 12_000);
    return () => window.clearInterval(timer);
  }, [authed, status]);

  const filteredOrders = useMemo(() => {
    const normalized = query.toLowerCase().trim();
    return orders.filter((order) => {
      if (!normalized) return true;
      return [order.orderNumber.toString(), order.customerName, order.customerPhone, order.restaurantName, order.addressText]
        .filter(Boolean)
        .some((value) => value!.toLowerCase().includes(normalized));
    });
  }, [orders, query]);

  async function refresh() {
    try {
      setLoading(true);
      const [orderData, driverData, cashData, restaurantData, ticketData, reportData] = await Promise.all([
        api.orders(status === "ALL" ? undefined : status),
        api.drivers(),
        api.driverCashSummary(),
        api.restaurants(),
        api.supportTickets(),
        api.dailyReport()
      ]);
      setOrders(orderData);
      setDrivers(driverData);
      setDriverCash(cashData);
      setRestaurants(restaurantData);
      setSupport(ticketData);
      setDailyReport(reportData);
      setLastUpdatedAt(new Date().toLocaleTimeString([], { hour: "2-digit", minute: "2-digit", second: "2-digit" }));
      if (selected) {
        const updated = orderData.find((item) => item.id === selected.id);
        if (updated) setSelected(updated);
      }
      setError(null);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Dashboard failed to load.");
    } finally {
      setLoading(false);
    }
  }

  async function openOrder(order: Order) {
    try {
      await loadOrderDetail(order.id);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Order failed to load.");
    }
  }

  async function loadOrderDetail(orderId: string) {
    const [order, cash, notes] = await Promise.all([
      api.order(orderId),
      api.orderCashLedger(orderId),
      api.orderNotes(orderId)
    ]);
    setSelected(order);
    setSelectedCash(cash);
    setSelectedNotes(notes);
  }

  async function updateStatus(order: Order, next: string) {
    try {
      setActionBusy(true);
      await api.updateStatus(order.id, next, "Admin dashboard update");
      await loadOrderDetail(order.id);
      await refresh();
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Status update failed.");
    } finally {
      setActionBusy(false);
    }
  }

  async function assign(order: Order, driverId: string) {
    if (!driverId) return;
    try {
      setActionBusy(true);
      await api.assignDriver(order.id, driverId);
      await loadOrderDetail(order.id);
      await refresh();
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Driver assignment failed.");
    } finally {
      setActionBusy(false);
    }
  }

  async function addNote(order: Order, note: string, noteType: string) {
    try {
      setActionBusy(true);
      await api.addOrderNote(order.id, note, noteType);
      await loadOrderDetail(order.id);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Note save failed.");
    } finally {
      setActionBusy(false);
    }
  }

  if (!authed) return <Login onSuccess={() => setAuthed(true)} />;

  return (
    <main className="dashboard-shell">
      <aside className="sidebar">
        <div className="brand">
          <div>N</div>
          <strong>Norin Eats</strong>
        </div>
        <nav>
          <a className="active"><ClipboardList size={18} /> Orders</a>
          <a><Bike size={18} /> Drivers</a>
          <a><Store size={18} /> Restaurants</a>
          <a><WalletCards size={18} /> Cash</a>
          <a><TicketCheck size={18} /> Support</a>
        </nav>
        <button
          className="logout"
          onClick={() => {
            api.logout();
            setAuthed(false);
          }}
        >
          <LogOut size={18} /> Logout
        </button>
      </aside>

      <section className="workspace">
        <header className="workspace-header">
          <div>
            <h1>Order board</h1>
            <span>{loading ? "Refreshing..." : `Polling every 12 seconds${lastUpdatedAt ? ` · updated ${lastUpdatedAt}` : ""}`}</span>
          </div>
          <button onClick={refresh} disabled={loading}>
            <RefreshCcw size={16} />
            Refresh
          </button>
        </header>

        {error && (
          <div className="error-banner action-banner">
            <span>{error}</span>
            <button onClick={refresh}>Retry</button>
          </div>
        )}

        <Stats orders={orders} drivers={drivers} restaurants={restaurants} support={support} />
        <PilotOpsPanel report={dailyReport} drivers={driverCash} orders={orders} />

        <div className="board-toolbar">
          <div className="search">
            <Search size={16} />
            <input value={query} onChange={(event) => setQuery(event.target.value)} placeholder="Search order, phone, village..." />
          </div>
          <div className="segmented">
            {statuses.map((item) => (
              <button key={item} className={status === item ? "active" : ""} onClick={() => setStatus(item)}>
                {item.replaceAll("_", " ")}
              </button>
            ))}
          </div>
          <span className="board-count">{filteredOrders.length} orders shown · {orders.filter(hasRestaurantTimeout).length} restaurant warnings</span>
        </div>

        <div className="board-grid">
          <section className="orders-table">
            <div className="table-head">
              <span>Order</span>
              <span>Customer</span>
              <span>Status</span>
              <span>Total</span>
            </div>
            {filteredOrders.length === 0 && (
              <div className="empty-table">
                <ClipboardList size={24} />
                <strong>No orders match this view</strong>
                <span>Try another status filter or clear the search.</span>
              </div>
            )}
            {filteredOrders.map((order) => (
              <button key={order.id} className={selected?.id === order.id ? "table-row selected" : "table-row"} onClick={() => openOrder(order)}>
                <span>
                  <b>#{order.orderNumber}</b>
                  <small>{order.restaurantName}</small>
                </span>
                <span>
                  <b>{order.customerName ?? "Customer"}</b>
                  <small>{order.customerPhone ?? "No phone"}</small>
                </span>
                <span>
                  <i className={`status status-${order.status.toLowerCase()}`}>{order.status.replaceAll("_", " ")}</i>
                  {hasRestaurantTimeout(order) && (
                    <small className="warning-line"><Clock size={12} /> Restaurant response &gt;{restaurantTimeoutMinutes}m</small>
                  )}
                </span>
                <span>{formatUzs(order.totalUzs)}</span>
              </button>
            ))}
          </section>

          <OrderDetail
            order={selected}
            drivers={drivers}
            cashLedger={selectedCash}
            notes={selectedNotes}
            onStatus={updateStatus}
            onAssign={assign}
            onAddNote={addNote}
            busy={actionBusy}
          />
        </div>
      </section>
    </main>
  );
}

function Login({ onSuccess }: { onSuccess: () => void }) {
  const [username, setUsername] = useState("admin");
  const [password, setPassword] = useState("admin12345");
  const [error, setError] = useState<string | null>(null);

  async function submit(event: React.FormEvent) {
    event.preventDefault();
    try {
      await api.login(username, password);
      onSuccess();
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Login failed.");
    }
  }

  return (
    <main className="login-shell">
      <form className="login-panel" onSubmit={submit}>
        <div className="brand large">
          <div>N</div>
          <strong>Norin Eats Admin</strong>
        </div>
        {error && <div className="error-banner">{error}</div>}
        <label>
          Username
          <input value={username} onChange={(event) => setUsername(event.target.value)} />
        </label>
        <label>
          Password
          <input type="password" value={password} onChange={(event) => setPassword(event.target.value)} />
        </label>
        <button className="primary">Login</button>
      </form>
    </main>
  );
}

function Stats({
  orders,
  drivers,
  restaurants,
  support
}: {
  orders: Order[];
  drivers: Driver[];
  restaurants: Restaurant[];
  support: SupportTicket[];
}) {
  const active = orders.filter((order) => !terminalStatuses.includes(order.status)).length;
  const onlineDrivers = drivers.filter((driver) => driver.status === "ONLINE").length;
  const openRestaurants = restaurants.filter((restaurant) => restaurant.status === "OPEN").length;
  const problems = orders.filter((order) => order.status === "PROBLEM").length + support.filter((ticket) => ticket.status === "OPEN").length;
  return (
    <div className="stats-grid">
      <div><span>Active orders</span><strong>{active}</strong></div>
      <div><span>Online drivers</span><strong>{onlineDrivers}</strong></div>
      <div><span>Open restaurants</span><strong>{openRestaurants}</strong></div>
      <div className={problems > 0 ? "danger" : ""}><span>Problems</span><strong>{problems}</strong></div>
    </div>
  );
}

function PilotOpsPanel({ report, drivers, orders }: { report: DailyOpsReport | null; drivers: DriverCashSummary[]; orders: Order[] }) {
  const timedOut = orders.filter(hasRestaurantTimeout).length;
  const checklist = [
    { label: "Restaurants responding", done: timedOut === 0 },
    { label: "Driver cash summary visible", done: drivers.length > 0 },
    { label: "Daily cash report available", done: Boolean(report) },
    { label: "Support queue checked", done: true }
  ];

  function exportCsv() {
    if (!report) return;
    const rows = [
      ["date", "total_orders", "delivered_orders", "cancelled_orders", "problem_orders", "gross_sales_uzs", "delivery_fees_uzs", "cash_expected_uzs", "cash_collected_uzs"],
      [report.date, report.totalOrders, report.deliveredOrders, report.cancelledOrders, report.problemOrders, report.grossSalesUzs, report.deliveryFeesUzs, report.cashExpectedUzs, report.cashCollectedUzs]
    ];
    const csv = rows.map((row) => row.join(",")).join("\n");
    const blob = new Blob([csv], { type: "text/csv;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const link = document.createElement("a");
    link.href = url;
    link.download = `norin-eats-daily-${report.date}.csv`;
    link.click();
    URL.revokeObjectURL(url);
  }

  return (
    <section className="pilot-panel">
      <div className="pilot-card checklist">
        <div className="section-title"><CheckCircle2 size={16} /><strong>Pilot checklist</strong></div>
        {checklist.map((item) => (
          <span key={item.label} className={item.done ? "check done" : "check warning"}>
            {item.done ? "Ready" : "Review"} · {item.label}
          </span>
        ))}
      </div>

      <div className="pilot-card report">
        <div className="section-title"><FileText size={16} /><strong>Daily report</strong></div>
        {report ? (
          <>
            <div className="report-grid">
              <span>Orders <b>{report.totalOrders}</b></span>
              <span>Delivery fees <b>{formatUzs(report.deliveryFeesUzs)}</b></span>
              <span>Cash expected <b>{formatUzs(report.cashExpectedUzs)}</b></span>
              <span>Cash collected <b>{formatUzs(report.cashCollectedUzs)}</b></span>
            </div>
            <button className="secondary" onClick={exportCsv}><Download size={14} /> Export CSV</button>
          </>
        ) : (
          <span className="muted">Report loading...</span>
        )}
      </div>

      <div className="pilot-card driver-cash">
        <div className="section-title"><WalletCards size={16} /><strong>Driver cash</strong></div>
        {drivers.slice(0, 3).map((driver) => (
          <span key={driver.driverId}>
            {driver.displayName} · expected {formatUzs(driver.cashExpectedUzs)} · balance {formatUzs(driver.cashBalanceUzs)}
          </span>
        ))}
        {drivers.length === 0 && <span className="muted">No approved drivers yet.</span>}
      </div>
    </section>
  );
}

function OrderDetail({
  order,
  drivers,
  cashLedger,
  notes,
  onStatus,
  onAssign,
  onAddNote,
  busy
}: {
  order: Order | null;
  drivers: Driver[];
  cashLedger: CashLedger[];
  notes: AdminOrderNote[];
  onStatus: (order: Order, status: string) => void;
  onAssign: (order: Order, driverId: string) => void;
  onAddNote: (order: Order, note: string, noteType: string) => void;
  busy: boolean;
}) {
  const [driverId, setDriverId] = useState("");
  const [note, setNote] = useState("");
  const [noteType, setNoteType] = useState("CORRECTION");

  useEffect(() => {
    setDriverId(order?.assignedDriverId ?? "");
    setNote("");
    setNoteType("CORRECTION");
  }, [order?.id]);

  if (!order) {
    return (
      <aside className="detail empty-detail">
        <ClipboardList size={28} />
        <strong>Select an order</strong>
        <span>Order details, driver assignment, cash and support actions appear here.</span>
      </aside>
    );
  }

  return (
    <aside className="detail">
      <div className="detail-title">
        <div>
          <h2>#{order.orderNumber}</h2>
          <span>{order.restaurantName}</span>
        </div>
        <div className="detail-icons">
          {hasRestaurantTimeout(order) && <Clock className="warning-icon" size={22} />}
          {order.status === "PROBLEM" && <AlertTriangle className="danger-icon" size={24} />}
        </div>
      </div>

      {hasRestaurantTimeout(order) && (
        <div className="warning-banner">Restaurant has not responded for {minutesSince(order.createdAt)} minutes. Call or message the restaurant before assigning a driver.</div>
      )}

      <div className="detail-block">
        <strong>Customer</strong>
        <span>{order.customerName ?? "Customer"} · {order.customerPhone ?? "No phone"}</span>
        <span>{order.addressText ?? "Address missing"}</span>
      </div>

      <div className="detail-block">
        <strong>Items</strong>
        {(order.items ?? []).map((item) => (
          <span key={item.id}>{item.quantity}x {item.name} · {formatUzs(item.lineTotalUzs)}</span>
        ))}
        <b>{formatUzs(order.totalUzs)}</b>
      </div>

      <div className="detail-block cash-box">
        <strong>Cash ledger</strong>
        <span>Payment: {order.paymentMethod} · delivery fee {formatUzs(order.deliveryFeeUzs)}</span>
        {cashLedger.map((row) => (
          <span key={row.id}>{(row.eventType ?? row.direction).replaceAll("_", " ")} · {formatUzs(row.amountUzs)} · {row.status}</span>
        ))}
        {cashLedger.length === 0 && <span>No ledger rows yet.</span>}
      </div>

      <div className="detail-block">
        <strong>Driver</strong>
        <div className="inline-form">
          <select value={driverId} onChange={(event) => setDriverId(event.target.value)}>
            <option value="">Assign driver</option>
            {drivers.map((driver) => (
              <option key={driver.id} value={driver.id}>
                {driver.displayName} · {driver.status}
              </option>
            ))}
          </select>
          <button disabled={busy || !driverId || terminalStatuses.includes(order.status)} onClick={() => onAssign(order, driverId)}>
            {busy ? "Working" : "Assign"}
          </button>
        </div>
        {terminalStatuses.includes(order.status) && <span>Terminal orders cannot receive a new driver.</span>}
      </div>

      <div className="detail-block">
        <strong>Status actions</strong>
        <div className="action-grid">
          {nextStatuses.map((status) => (
            <button key={status} disabled={busy || order.status === status} onClick={() => onStatus(order, status)}>
              {status.replaceAll("_", " ")}
            </button>
          ))}
        </div>
      </div>

      <div className="detail-block">
        <strong>Timeline</strong>
        {(order.timeline ?? []).map((event) => (
          <span key={`${event.status}-${event.createdAt}`}>{event.status.replaceAll("_", " ")} · {event.source}{event.note ? ` · ${event.note}` : ""}</span>
        ))}
      </div>

      <div className="detail-block">
        <strong>Admin notes</strong>
        <div className="inline-form correction-form">
          <select value={noteType} onChange={(event) => setNoteType(event.target.value)}>
            <option value="CORRECTION">Correction</option>
            <option value="CASH_NOTE">Cash note</option>
          </select>
          <input value={note} onChange={(event) => setNote(event.target.value)} placeholder="Manual correction note..." />
          <button disabled={busy || !note.trim()} onClick={() => {
            const trimmed = note.trim();
            if (!trimmed) return;
            onAddNote(order, trimmed, noteType);
            setNote("");
          }}>Save</button>
        </div>
        {notes.map((item) => (
          <span key={item.id}>{item.noteType.replaceAll("_", " ")} · {item.note}</span>
        ))}
        {notes.length === 0 && <span>No admin notes yet.</span>}
      </div>
    </aside>
  );
}

createRoot(document.getElementById("root")!).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);
