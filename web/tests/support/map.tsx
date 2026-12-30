import { forwardRef, useImperativeHandle, type ReactNode } from "react";

const StubMap = forwardRef<unknown, { children?: ReactNode }>(function StubMap({ children }, ref) {
  useImperativeHandle(ref, () => ({ flyTo: () => {}, fitBounds: () => {} }));
  return <div data-testid="map">{children}</div>;
});

export default StubMap;

export function Marker({ latitude, longitude, children }: { latitude: number; longitude: number; children?: ReactNode }) {
  return <div data-testid="marker" data-position={`${latitude},${longitude}`}>{children}</div>;
}

export function Source({ id, data, children }: { id: string; data: { geometry: { coordinates: unknown[] } }; children?: ReactNode }) {
  return <div data-testid={id} data-points={data.geometry.coordinates.length}>{children}</div>;
}

export function Layer({ paint }: { paint: Record<string, unknown> }) {
  return <span data-testid="line" data-dashed={"line-dasharray" in paint} />;
}

export const NavigationControl = () => null;
