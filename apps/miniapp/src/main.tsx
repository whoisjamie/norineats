import React, { useEffect, useMemo, useState } from "react";
import { createRoot } from "react-dom/client";
import { ArrowLeft, Bike, Clock, Home, MapPin, Minus, Phone, Plus, ShoppingBag, Ticket, UserRound } from "lucide-react";
import { api, authenticate } from "./api";
import { setupTelegram, tg, useMainAction } from "./telegram";
import type { Address, CartLine, Menu, MenuItem, Order, Restaurant, User } from "./types";
import "./styles.css";

const formatUzs = (value: number) => `${value.toLocaleString("uz-UZ")} so'm`;

type Screen = "home" | "restaurant" | "cart" | "orders" | "tracking" | "profile";

function App() {
  const [screen, setScreen] = useState<Screen>("home");
  const [user, setUser] = useState<User | null>(null);
  const [addresses, setAddresses] = useState<Address[]>([]);
  const [restaurants, setRestaurants] = useState<Restaurant[]>([]);
  const [menu, setMenu] = useState<Menu | null>(null);
  const [cart, setCart] = useState<CartLine[]>([]);
  const [orders, setOrders] = useState<Order[]>([]);
  const [activeOrder, setActiveOrder] = useState<Order | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const selectedAddress = addresses.find((item) => item.isDefault) ?? addresses[0];

  useEffect(() => {
    setupTelegram();
    void bootstrap();
  }, []);

  useEffect(() => {
    const backButton = tg?.BackButton;
    if (!backButton) return;
    if (screen === "home") {
      backButton.hide();
      return;
    }
    backButton.onClick(goBack);
    backButton.show();
    return () => backButton.offClick(goBack);
  }, [screen, menu]);

  useEffect(() => {
    if (screen !== "cart" || cart.length === 0) return;
    const cleanup = useMainAction(`Buyurtma berish - ${formatUzs(cartTotal)}`, true, () => void checkout());
    return cleanup;
  }, [screen, cart]);

  const cartTotal = useMemo(() => cart.reduce((sum, line) => sum + line.item.priceUzs * line.quantity, 0), [cart]);

  function goBack() {
    if (screen === "restaurant") setScreen("home");
    else if (screen === "cart") setScreen(menu ? "restaurant" : "home");
    else setScreen("home");
  }

  async function bootstrap() {
    try {
      setLoading(true);
      const auth = await authenticate();
      setUser(auth.user);
      const [addressData, restaurantData, orderData] = await Promise.all([api.addresses(), api.restaurants(), api.orders()]);
      setAddresses(addressData);
      setRestaurants(restaurantData);
      setOrders(orderData);
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Mini App failed to load.");
    } finally {
      setLoading(false);
    }
  }

  async function openRestaurant(restaurant: Restaurant) {
    setError(null);
    setLoading(true);
    try {
      setMenu(await api.menu(restaurant.id));
      setScreen("restaurant");
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Menu failed to load.");
    } finally {
      setLoading(false);
    }
  }

  function addToCart(item: MenuItem) {
    tg?.HapticFeedback?.selectionChanged();
    setCart((current) => {
      const existing = current.find((line) => line.item.id === item.id);
      if (existing) {
        return current.map((line) => (line.item.id === item.id ? { ...line, quantity: line.quantity + 1 } : line));
      }
      return [...current, { item, quantity: 1 }];
    });
  }

  function changeQuantity(itemId: string, delta: number) {
    setCart((current) =>
      current
        .map((line) => (line.item.id === itemId ? { ...line, quantity: Math.max(0, line.quantity + delta) } : line))
        .filter((line) => line.quantity > 0)
    );
  }

  async function checkout() {
    if (!menu || cart.length === 0) return;
    setLoading(true);
    try {
      const order = await api.createOrder({
        restaurantId: menu.restaurant.id,
        addressId: selectedAddress?.id,
        deliveryMode: "EXPRESS",
        paymentMethod: "CASH",
        customerNote: selectedAddress?.landmark,
        items: cart.map((line) => ({ menuItemId: line.item.id, quantity: line.quantity, note: line.note }))
      });
      setCart([]);
      setActiveOrder(order);
      setOrders((current) => [order, ...current]);
      setScreen("tracking");
      tg?.HapticFeedback?.notificationOccurred("success");
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Order failed.");
      tg?.HapticFeedback?.notificationOccurred("error");
    } finally {
      setLoading(false);
    }
  }

  async function openOrder(order: Order) {
    setLoading(true);
    try {
      const full = await api.order(order.id);
      setActiveOrder(full);
      setScreen("tracking");
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : "Order failed to load.");
    } finally {
      setLoading(false);
    }
  }

  async function createDemoAddress() {
    const address = await api.createAddress({
      label: "Uy",
      mahalla: "Soybo'yi",
      landmark: "12-maktab orqasi, ko'k darvoza",
      locationSource: "MANUAL",
      isDefault: true
    });
    setAddresses([address, ...addresses.map((item) => ({ ...item, isDefault: false }))]);
  }

  return (
    <main className="app-shell">
      <header className="topbar">
        {screen !== "home" ? (
          <button className="icon-button" onClick={goBack} aria-label="Back">
            <ArrowLeft size={19} />
          </button>
        ) : (
          <div className="brand-mark">N</div>
        )}
        <div>
          <strong>Norin Eats</strong>
          <span>{selectedAddress ? selectedAddress.landmark ?? selectedAddress.label : "Manzil tanlanmagan"}</span>
        </div>
        <button className="cart-pill" onClick={() => setScreen("cart")}>
          <ShoppingBag size={16} />
          {cart.reduce((sum, line) => sum + line.quantity, 0)}
        </button>
      </header>

      {error && (
        <div className="error-banner app-error">
          <span>{error}</span>
          <button onClick={bootstrap}>Qayta urinish</button>
        </div>
      )}
      {loading && <div className="loading-bar" />}

      {loading && restaurants.length === 0 && orders.length === 0 && (
        <section className="screen">
          <div className="skeleton-card large" />
          <div className="skeleton-card" />
          <div className="skeleton-card" />
        </section>
      )}

      {!(loading && restaurants.length === 0 && orders.length === 0) && screen === "home" && (
        <HomeScreen
          user={user}
          address={selectedAddress}
          restaurants={restaurants}
          orders={orders}
          onCreateAddress={createDemoAddress}
          onRestaurant={openRestaurant}
          onOrders={() => setScreen("orders")}
          onProfile={() => setScreen("profile")}
          onOrder={openOrder}
        />
      )}
      {screen === "restaurant" && menu && <RestaurantScreen menu={menu} cart={cart} onAdd={addToCart} onCart={() => setScreen("cart")} />}
      {screen === "cart" && (
        <CartScreen
          cart={cart}
          address={selectedAddress}
          restaurant={menu?.restaurant}
          onChangeQuantity={changeQuantity}
          onCheckout={checkout}
          onCreateAddress={createDemoAddress}
        />
      )}
      {screen === "orders" && <OrdersScreen orders={orders} onOpen={openOrder} />}
      {screen === "tracking" && activeOrder && <TrackingScreen order={activeOrder} onSupport={() => setScreen("profile")} />}
      {screen === "profile" && <ProfileScreen user={user} addresses={addresses} onCreateAddress={createDemoAddress} />}

      <nav className="tabbar">
        <button className={screen === "home" ? "active" : ""} onClick={() => setScreen("home")}>
          <Home size={18} />
          <span>Home</span>
        </button>
        <button className={screen === "orders" ? "active" : ""} onClick={() => setScreen("orders")}>
          <Bike size={18} />
          <span>Orders</span>
        </button>
        <button className={screen === "profile" ? "active" : ""} onClick={() => setScreen("profile")}>
          <UserRound size={18} />
          <span>Profile</span>
        </button>
      </nav>
    </main>
  );
}

function HomeScreen({
  user,
  address,
  restaurants,
  orders,
  onCreateAddress,
  onRestaurant,
  onOrders,
  onProfile,
  onOrder
}: {
  user: User | null;
  address?: Address;
  restaurants: Restaurant[];
  orders: Order[];
  onCreateAddress: () => void;
  onRestaurant: (restaurant: Restaurant) => void;
  onOrders: () => void;
  onProfile: () => void;
  onOrder: (order: Order) => void;
}) {
  const activeOrder = orders.find((order) => !["DELIVERED", "CANCELLED", "RESTAURANT_REJECTED"].includes(order.status));
  return (
    <section className="screen">
      <div className="route-banner">
        <div>
          <strong>Bugun 13:00 Soybo'yi yo'nalishi</strong>
          <span>12:30 gacha buyurtma bering. Express va naqd to'lov mavjud.</span>
        </div>
        <Ticket size={28} />
      </div>

      <div className="address-row">
        <MapPin size={18} />
        <div>
          <span>Yetkazish manzili</span>
          <strong>{address ? address.landmark ?? address.label : "Telegram orqali joylashuv yuboring"}</strong>
        </div>
        {!address && <button onClick={onCreateAddress}>Qo'shish</button>}
      </div>

      {activeOrder && (
        <button className="active-order" onClick={() => onOrder(activeOrder)}>
          <Clock size={18} />
          <div>
            <span>Faol buyurtma #{activeOrder.orderNumber}</span>
            <strong>{activeOrder.status.replaceAll("_", " ")}</strong>
          </div>
        </button>
      )}

      <div className="quick-grid">
        <button onClick={onOrders}>📦 Buyurtmalarim</button>
        <button onClick={onProfile}>📍 Manzillarim</button>
      </div>

      <h2>Restoranlar</h2>
      <div className="restaurant-list">
        {restaurants.length === 0 && <div className="empty-state">Hozircha ochiq restoranlar yuklanmadi. Birozdan so'ng qayta urinib ko'ring.</div>}
        {restaurants.map((restaurant) => (
          <button className="restaurant-card" key={restaurant.id} disabled={restaurant.status !== "OPEN"} onClick={() => onRestaurant(restaurant)}>
            {restaurant.imageUrl && <img src={restaurant.imageUrl} alt="" />}
            <div>
              <strong>{restaurant.name}</strong>
              <span>{restaurant.address}</span>
              <small>
                {restaurant.defaultPrepMinutes} daqiqa · {formatUzs(restaurant.deliveryFeeUzs)}
              </small>
            </div>
            <b className={restaurant.status === "OPEN" ? "status-open" : "status-closed"}>{restaurant.status}</b>
          </button>
        ))}
      </div>
    </section>
  );
}

function RestaurantScreen({ menu, cart, onAdd, onCart }: { menu: Menu; cart: CartLine[]; onAdd: (item: MenuItem) => void; onCart: () => void }) {
  const count = cart.reduce((sum, line) => sum + line.quantity, 0);
  const unavailableCount = menu.categories.flatMap((category) => category.items).filter((item) => !item.isAvailable).length;
  return (
    <section className="screen">
      <div className="restaurant-hero">
        {menu.restaurant.imageUrl && <img src={menu.restaurant.imageUrl} alt="" />}
        <div>
          <h1>{menu.restaurant.name}</h1>
          <p>{menu.restaurant.address}</p>
          <span>{menu.restaurant.defaultPrepMinutes} daqiqa · Min {formatUzs(menu.restaurant.minOrderUzs)}</span>
        </div>
      </div>

      {unavailableCount > 0 && <div className="notice-banner">{unavailableCount} ta mahsulot vaqtincha mavjud emas.</div>}

      {menu.categories.map((category) => (
        <div className="menu-section" key={category.id}>
          <h2>{category.name}</h2>
          {category.items.length === 0 && <div className="empty-state">Bu bo'limda hozircha mahsulot yo'q.</div>}
          {category.items.map((item) => (
            <article className={!item.isAvailable ? "menu-item unavailable" : "menu-item"} key={item.id}>
              {item.imageUrl && <img src={item.imageUrl} alt="" />}
              <div>
                <strong>{item.name}</strong>
                <span>{item.description}</span>
                <b>{formatUzs(item.priceUzs)}</b>
              </div>
              <button disabled={!item.isAvailable} onClick={() => onAdd(item)}>
                <Plus size={18} />
              </button>
            </article>
          ))}
        </div>
      ))}

      {count > 0 && (
        <button className="floating-action" onClick={onCart}>
          <ShoppingBag size={18} />
          Savatni ochish · {count}
        </button>
      )}
    </section>
  );
}

function CartScreen({
  cart,
  address,
  restaurant,
  onChangeQuantity,
  onCheckout,
  onCreateAddress
}: {
  cart: CartLine[];
  address?: Address;
  restaurant?: Restaurant;
  onChangeQuantity: (itemId: string, delta: number) => void;
  onCheckout: () => void;
  onCreateAddress: () => void;
}) {
  const subtotal = cart.reduce((sum, line) => sum + line.item.priceUzs * line.quantity, 0);
  const delivery = restaurant ? restaurant.deliveryFeeUzs : 0;
  return (
    <section className="screen">
      <h1>Savat</h1>
      {cart.length === 0 ? (
        <div className="empty-state">Savat bo'sh. Restoran tanlab, taom qo'shing.</div>
      ) : (
        <div className="cart-list">
          {cart.map((line) => (
            <article className="cart-line" key={line.item.id}>
              <div>
                <strong>{line.item.name}</strong>
                <span>{formatUzs(line.item.priceUzs)}</span>
              </div>
              <div className="stepper">
                <button onClick={() => onChangeQuantity(line.item.id, -1)}>
                  <Minus size={15} />
                </button>
                <b>{line.quantity}</b>
                <button onClick={() => onChangeQuantity(line.item.id, 1)}>
                  <Plus size={15} />
                </button>
              </div>
            </article>
          ))}
        </div>
      )}

      <div className="checkout-panel">
        <div className="address-row compact">
          <MapPin size={18} />
          <div>
            <span>Manzil</span>
            <strong>{address ? address.landmark ?? address.label : "Manzil kerak"}</strong>
          </div>
          {!address && <button onClick={onCreateAddress}>Qo'shish</button>}
        </div>
        <div className="total-row">
          <span>Taomlar</span>
          <b>{formatUzs(subtotal)}</b>
        </div>
        <div className="total-row">
          <span>Yetkazish</span>
          <b>{formatUzs(delivery)}</b>
        </div>
        <div className="total-row grand">
          <span>Jami</span>
          <b>{formatUzs(subtotal + delivery)}</b>
        </div>
        {!address && <div className="checkout-warning">Buyurtma berish uchun yetkazish manzili kerak.</div>}
        {cart.length === 0 && <div className="checkout-warning">Savatga kamida bitta taom qo'shing.</div>}
        <button className="primary" disabled={!address || cart.length === 0} onClick={onCheckout}>
          Buyurtma berish
        </button>
      </div>
    </section>
  );
}

function OrdersScreen({ orders, onOpen }: { orders: Order[]; onOpen: (order: Order) => void }) {
  return (
    <section className="screen">
      <h1>Buyurtmalarim</h1>
      {orders.length === 0 ? (
        <div className="empty-state">Hali buyurtma yo'q.</div>
      ) : (
        <div className="order-list">
          {orders.map((order) => (
            <button className="order-card" key={order.id} onClick={() => onOpen(order)}>
              <div>
                <strong>#{order.orderNumber} · {order.restaurantName}</strong>
                <span>{order.status.replaceAll("_", " ")}</span>
              </div>
              <b>{formatUzs(order.totalUzs)}</b>
            </button>
          ))}
        </div>
      )}
    </section>
  );
}

function TrackingScreen({ order, onSupport }: { order: Order; onSupport: () => void }) {
  const steps = ["AWAITING_RESTAURANT", "PREPARING", "READY_FOR_PICKUP", "DRIVER_ASSIGNED", "ON_THE_WAY", "NEARBY", "DELIVERED"];
  const current = Math.max(0, steps.indexOf(order.status));
  const needsSupport = ["PROBLEM", "CANCELLED", "RESTAURANT_REJECTED"].includes(order.status);
  return (
    <section className="screen">
      <h1>Buyurtma #{order.orderNumber}</h1>
      <div className="tracking-card">
        <strong>{order.restaurantName}</strong>
        <span>{order.addressText}</span>
        <b>{formatUzs(order.totalUzs)}</b>
      </div>
      {needsSupport && <div className="notice-banner problem">Holat: {order.status.replaceAll("_", " ")}. Operator bilan bog'laning.</div>}
      <div className="timeline">
        {steps.map((step, index) => (
          <div className={index <= current ? "done" : ""} key={step}>
            <i />
            <span>{step.replaceAll("_", " ")}</span>
          </div>
        ))}
      </div>
      <div className="driver-strip">
        <Phone size={18} />
        <div>
          <span>Haydovchi</span>
          <strong>{order.assignedDriverName ?? "Tez orada biriktiriladi"}</strong>
        </div>
      </div>
      <button className="secondary" onClick={onSupport}>☎️ Yordam</button>
    </section>
  );
}

function ProfileScreen({ user, addresses, onCreateAddress }: { user: User | null; addresses: Address[]; onCreateAddress: () => void }) {
  return (
    <section className="screen">
      <h1>Profil</h1>
      <div className="profile-card">
        <div className="avatar">{user?.firstName?.[0] ?? "N"}</div>
        <div>
          <strong>{user?.firstName ?? "Norin Eats mijozi"}</strong>
          <span>{user?.phone ?? "Telefon bot orqali olinadi"}</span>
        </div>
      </div>
      <h2>Manzillar</h2>
      <div className="address-list">
        {addresses.map((address) => (
          <div className="address-row" key={address.id}>
            <MapPin size={18} />
            <div>
              <span>{address.label}</span>
              <strong>{address.landmark ?? address.houseDescription ?? "Mo'ljal kiritilmagan"}</strong>
            </div>
          </div>
        ))}
        <button className="secondary" onClick={onCreateAddress}>Manzil qo'shish</button>
      </div>
    </section>
  );
}

createRoot(document.getElementById("root")!).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>
);
