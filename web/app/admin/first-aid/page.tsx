"use client";

import useAuth from "@/hooks/auth/useAuth";
import Loading from "@/components/ui/Loading";
import FirstAidEditor from "@/components/Admin/FirstAid/FirstAidEditor";

export default function AdminFirstAidPage() {
  const { user } = useAuth();
  if (!user) return <Loading />;
  return <FirstAidEditor />;
}
