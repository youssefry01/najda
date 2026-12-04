"use client";

import useAuth from "@/hooks/auth/useAuth";
import Loading from "@/components/ui/Loading";
import DevicesFeed from "@/components/Admin/DevicesFeed";

export default function AdminDevicesPage() {
  const { user } = useAuth();
  if (!user) return <Loading />;
  return <DevicesFeed />;
}