// Add to the student portal dashboard. Change the import to match your project.
import { useEffect, useState } from "react";
import { supabase } from "@/integrations/supabase/client";

export function AppAccessCode() {
  const [code, setCode] = useState<string | null>(null);

  useEffect(() => {
    // The database returns a row only to its owner, and only after a payment.
    // "as any" because the generated types do not know the new table yet.
    (supabase as any)
      .from("student_app_codes")
      .select("code")
      .maybeSingle()
      .then(({ data }: { data: { code: string } | null }) => setCode(data?.code ?? null));
  }, []);

  if (!code) return null;
  return (
    <div className="rounded-lg border p-4">
      <p className="text-sm">Your student app code</p>
      <p className="text-2xl font-bold tracking-widest">{code}</p>
      <p className="text-sm">Sign in to the app with your website email and password, then enter this code.</p>
    </div>
  );
}
