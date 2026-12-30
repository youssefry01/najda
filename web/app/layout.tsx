import type { Metadata } from "next";
import { siteMetadata } from "@/seo/metadata";

import Header from "@/components/Header/Header";
import Footer from "@/components/Footer/Footer";
import "./globals.css";
import Providers from "./providers";
import ProfileGate from "@/components/Auth/ProfileGate";
import DisabledGate from "@/components/Auth/DisabledGate";
import MedicalOnboardingGate from "@/components/Auth/MedicalOnboardingGate";
import { NextIntlClientProvider } from "next-intl";
import { getLocale, getMessages } from "next-intl/server";
import { LANGUAGES } from "@/lib/locale/languages";

export const metadata: Metadata = siteMetadata;

export default async function RootLayout({
  children,
}: Readonly<{
  children: React.ReactNode;
}>) {

  const locale = await getLocale();
  const messages = await getMessages();

  return (
    <html
      lang={locale}
      dir={LANGUAGES.find((language) => language.id === locale)?.dir ?? "ltr"}
      className="antialiased scroll-smooth"
      suppressHydrationWarning
    >
      <script async src="https://www.googletagmanager.com/gtm.js?id=G-XW9RWGDCS7"></script>
      <script
        dangerouslySetInnerHTML={{
          __html: `window.dataLayer = window.dataLayer || [];
          function gtag(){window.dataLayer.push(arguments);}
          gtag('js', new Date());`,
        }}
      />
      <body>
      <NextIntlClientProvider locale={locale} messages={messages}>
      <Providers>
          <div className="flex flex-col min-h-screen">
            <Header />
              {/* Not a <main>: every page brings its own, and there may only be one. */}
              <div className="flex-1">
                <DisabledGate>
                <ProfileGate>
                  <MedicalOnboardingGate>
                    {children}
                  </MedicalOnboardingGate>
                </ProfileGate>
                </DisabledGate>
              </div>
            <Footer />
          </div>
      </Providers>
      </NextIntlClientProvider>
      </body>
    </html>
  );
}
