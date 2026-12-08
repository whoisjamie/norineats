export type User = {
  id: string;
  telegramId?: number;
  firstName?: string;
  phone?: string;
  role: string;
  language: string;
};

export type Address = {
  id: string;
  label: string;
  villageName?: string;
  landmark?: string;
  houseDescription?: string;
  latitude?: number;
  longitude?: number;
  locationSource: string;
  isDefault: boolean;
};

export type Restaurant = {
  id: string;
  name: string;
  slug: string;
  villageName?: string;
  address: string;
  status: string;
  defaultPrepMinutes: number;
  deliveryFeeUzs: number;
  minOrderUzs: number;
  imageUrl?: string;
};

export type MenuItem = {
  id: string;
  restaurantId: string;
  categoryId?: string;
  name: string;
  description?: string;
  priceUzs: number;
  imageUrl?: string;
  isAvailable: boolean;
  isPopular: boolean;
};

export type MenuCategory = {
  id: string;
  name: string;
  items: MenuItem[];
};

export type Menu = {
  restaurant: Restaurant;
  categories: MenuCategory[];
};

export type CartLine = {
  item: MenuItem;
  quantity: number;
  note?: string;
};

export type Order = {
  id: string;
  orderNumber: number;
  restaurantName: string;
  status: string;
  totalUzs: number;
  deliveryFeeUzs: number;
  subtotalUzs: number;
  addressText?: string;
  assignedDriverName?: string;
  createdAt: string;
  items?: Array<{
    id: string;
    name: string;
    quantity: number;
    lineTotalUzs: number;
  }>;
  timeline?: Array<{
    status: string;
    source: string;
    note?: string;
    createdAt: string;
  }>;
};

