import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { NextIntlClientProvider } from "next-intl";
import type { ReactElement } from "react";
import ar from "@/messages/ar.json";
import en from "@/messages/en.json";

/** Renders with everything a screen expects around it, in English or Arabic. */
export function renderApp(ui: ReactElement, { locale = "en" }: { locale?: "en" | "ar" } = {}) {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrap = (children: ReactElement) => (
    <NextIntlClientProvider locale={locale} messages={locale === "ar" ? ar : en} timeZone="Africa/Cairo">
      <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
    </NextIntlClientProvider>
  );
  const view = render(wrap(ui));
  return { ...view, queryClient, user: userEvent.setup(), rerender: (next: ReactElement) => view.rerender(wrap(next)) };
}
