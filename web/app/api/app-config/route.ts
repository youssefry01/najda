import { API_BASE_URL, WS_URL } from "@/lib/config/backend";

/** Fixed when the site is built, like every NEXT_PUBLIC setting: redeploy after changing them. */
export const dynamic = "force-static";

/** Which backend the mobile app has to use. It asks at every start, so moving the backend needs no new app. */
export function GET() {
  return Response.json({ apiBaseUrl: API_BASE_URL, wsUrl: WS_URL });
}
