import type { NextConfig } from "next";
import createNextIntlPlugin from "next-intl/plugin";
import * as fs from "fs";
import * as path from "path";

const mapLibreSrcDir = path.join(__dirname, "node_modules/maplibre-gl/dist");
const mapLibreDestDir = path.join(__dirname, "public/maplibre");

const filesToCopy = ["maplibre-gl-worker.mjs", "maplibre-gl-shared.mjs"];

if (fs.existsSync(mapLibreSrcDir)) {
  fs.mkdirSync(mapLibreDestDir, { recursive: true });
  for (const file of filesToCopy) {
    const src = path.join(mapLibreSrcDir, file);
    const dest = path.join(mapLibreDestDir, file);
    const upToDate = fs.existsSync(dest) && fs.statSync(dest).size === fs.statSync(src).size;
    if (!upToDate) fs.copyFileSync(src, dest);
  }
}

const withNextIntl = createNextIntlPlugin("./i18n/request.ts");

/**
 * What a browser may do with our pages. No other site may put NAJDA in a frame (a fake page could trick someone into
 * pressing a real button), and only NAJDA itself may use the camera, microphone and location.
 */
const SECURITY_HEADERS = [
  { key: "Content-Security-Policy", value: "frame-ancestors 'none'; object-src 'none'; base-uri 'self'" },
  { key: "X-Frame-Options", value: "DENY" },
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "Permissions-Policy", value: "camera=(self), microphone=(self), geolocation=(self), payment=(), usb=()" },
];

const nextConfig: NextConfig = {
  poweredByHeader: false,
  turbopack: { root: __dirname },
  output: "standalone",
  images: {
    remotePatterns: [
      {
        protocol: 'https',
        hostname: 'rnnhdvkbvqlvtcngrvzc.supabase.co',
        port: '',
        pathname: '/storage/v1/object/public/**',
      },
    ],
  },
  async redirects() {
    return [
      {
        // Browser fallback for the mobile app's sign-in links when the app isn't installed.
        source: "/auth/action",
        destination: "/login",
        permanent: false,
      },
    ];
  },
  async headers() {
    return [
      { source: "/:path*", headers: SECURITY_HEADERS },
      {
        source: "/.well-known/apple-app-site-association",
        headers: [{ key: "Content-Type", value: "application/json" }],
      },
    ];
  },
};

export default withNextIntl(nextConfig);