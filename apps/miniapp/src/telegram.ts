type TelegramButton = {
  setText(text: string): TelegramButton;
  show(): TelegramButton;
  hide(): TelegramButton;
  enable(): TelegramButton;
  disable(): TelegramButton;
  showProgress(leaveActive?: boolean): TelegramButton;
  hideProgress(): TelegramButton;
  onClick(callback: () => void): TelegramButton;
  offClick(callback: () => void): TelegramButton;
};

type TelegramWebApp = {
  initData: string;
  colorScheme?: "light" | "dark";
  ready(): void;
  expand(): void;
  BackButton?: {
    show(): void;
    hide(): void;
    onClick(callback: () => void): void;
    offClick(callback: () => void): void;
  };
  MainButton?: TelegramButton;
  BottomButton?: TelegramButton;
  HapticFeedback?: {
    notificationOccurred(type: "success" | "warning" | "error"): void;
    selectionChanged(): void;
  };
};

declare global {
  interface Window {
    Telegram?: {
      WebApp?: TelegramWebApp;
    };
  }
}

export const tg = window.Telegram?.WebApp;

export function setupTelegram() {
  tg?.ready();
  tg?.expand();
  document.documentElement.dataset.telegram = tg ? "true" : "false";
  if (tg?.colorScheme) document.documentElement.dataset.theme = tg.colorScheme;
}

export function setTelegramBackButton(visible: boolean, onClick: () => void) {
  const button = tg?.BackButton;
  if (!button) return;
  button.offClick(onClick);
  if (visible) {
    button.onClick(onClick);
    button.show();
  } else {
    button.hide();
  }
}

export function useMainAction(label: string, enabled: boolean, onClick: () => void) {
  const button = tg?.BottomButton ?? tg?.MainButton;
  if (!button) return () => {};
  button.setText(label).show();
  if (enabled) button.enable();
  else button.disable();
  button.onClick(onClick);
  return () => {
    button.offClick(onClick);
    button.hide();
  };
}

