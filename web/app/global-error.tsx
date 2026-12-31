"use client";

/**
 * Replaces the whole page when even the layout failed, so nothing of the app can be relied on here: no styles, no
 * translations. Both languages are shown.
 */
export default function GlobalError({ retry }: { error: unknown; retry: () => void }) {
  return (
    <html lang="en">
      <body style={{ fontFamily: "system-ui, sans-serif", textAlign: "center", padding: "20vh 24px", colorScheme: "light dark" }}>
        <title>NAJDA</title>
        <h1>Something went wrong</h1>
        <p lang="ar" dir="rtl">حدث خطأ ما</p>
        <button type="button" onClick={retry} style={{ padding: "12px 20px", fontSize: 16 }}>Try again · حاول مرة أخرى</button>
        <p>In an emergency call · في حالة الطوارئ اتصل: <strong dir="ltr">122 · 123 · 180</strong></p>
      </body>
    </html>
  );
}
