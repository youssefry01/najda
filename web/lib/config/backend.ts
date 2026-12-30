/**
 * An address from the environment, safe to append a path to: no trailing slash and no doubled one inside. The
 * backend refuses `//api/...` and `//ws`, so one stray slash in a hosting dashboard would otherwise break the site.
 */
export function cleanUrl(raw: string | undefined): string {
  return (raw ?? "").trim().replace(/([^:])\/{2,}/g, "$1/").replace(/\/+$/, "");
}

export const API_BASE_URL = cleanUrl(process.env.NEXT_PUBLIC_API_BASE_URL);
export const WS_URL = cleanUrl(process.env.NEXT_PUBLIC_WS_URL);
