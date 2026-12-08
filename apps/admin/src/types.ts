export type Order = {
  id: string;
  orderNumber: number;
  customerName?: string;
  customerPhone?: string;
  restaurantName: string;
  addressText?: string;
  assignedDriverId?: string;
  assignedDriverName?: string;
  status: string;
  deliveryMode: string;
  paymentMethod: string;
  subtotalUzs: number;
  deliveryFeeUzs: number;
  totalUzs: number;
  customerNote?: string;
  createdAt: string;
  items?: Array<{ id: string; name: string; quantity: number; lineTotalUzs: number }>;
  timeline?: Array<{ status: string; source: string; note?: string; createdAt: string }>;
};

export type CashLedger = {
  id: string;
  orderId?: string;
  orderNumber?: number;
  driverId?: string;
  driverName?: string;
  restaurantId?: string;
  restaurantName?: string;
  direction: string;
  eventType?: string;
  amountUzs: number;
  status: string;
  createdAt: string;
};

export type DriverCashSummary = {
  driverId: string;
  displayName: string;
  status: string;
  deliveredCashOrders: number;
  cashExpectedUzs: number;
  cashCollectedUzs: number;
  restaurantPayableUzs: number;
  deliveryFeesUzs: number;
  cashBalanceUzs: number;
};

export type DailyOpsReport = {
  date: string;
  totalOrders: number;
  deliveredOrders: number;
  cancelledOrders: number;
  problemOrders: number;
  grossSalesUzs: number;
  deliveryFeesUzs: number;
  cashExpectedUzs: number;
  cashCollectedUzs: number;
};

export type AdminOrderNote = {
  id: string;
  orderId: string;
  adminUserId?: string;
  adminUsername?: string;
  noteType: string;
  note: string;
  createdAt: string;
};

export type Driver = {
  id: string;
  displayName: string;
  phone?: string;
  status: string;
  cashBalanceUzs: number;
};

export type Restaurant = {
  id: string;
  name: string;
  address: string;
  status: string;
  defaultPrepMinutes: number;
  deliveryFeeUzs: number;
};

export type SupportTicket = {
  id: string;
  orderId?: string;
  status: string;
  reason: string;
  createdAt: string;
};
