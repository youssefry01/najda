/**
 * MapLibre draws labels on a WebGL canvas and cannot shape Arabic by itself: letters come out unjoined and
 * reversed. Its RTL text plugin fixes that. Importing this module (for its side effect) registers the plugin once
 * per page load, before any map is created.
 *
 * lazy = true: the plugin file is only downloaded when a label that needs it is actually drawn.
 */
const RTL_PLUGIN_URL = "https://unpkg.com/@mapbox/mapbox-gl-rtl-text@0.3.0/dist/mapbox-gl-rtl-text.js";

declare global {
  interface Window {
    __mapRtlRegistered?: boolean;
  }
}

if (typeof window !== "undefined" && !window.__mapRtlRegistered) {
  window.__mapRtlRegistered = true;
  import("maplibre-gl")
    .then((mod) => {
      const lib = (mod as { default?: typeof mod }).default ?? mod;
      return lib.setRTLTextPlugin(RTL_PLUGIN_URL, true);
    })
    .catch(() => {
      // Plugin failed to load (offline / blocked): the map still works, Arabic labels just look unjoined.
      window.__mapRtlRegistered = false;
    });
}

export {};
