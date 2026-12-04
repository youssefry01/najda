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
              <main className="flex-1">
                <DisabledGate>
                <ProfileGate>
                  <MedicalOnboardingGate>
                    {children}
                  </MedicalOnboardingGate>
                </ProfileGate>
                </DisabledGate>
              </main>
            <Footer />
          </div>
      </Providers>
      </NextIntlClientProvider>
      </body>
    </html>
  );
}
