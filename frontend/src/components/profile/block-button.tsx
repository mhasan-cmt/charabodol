"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";

/** Block / unblock from a public profile (EC14). Hidden for visitors and on my own profile. */
export function BlockButton({ publicId }: { publicId: string }) {
  const t = useTranslations("Block");
  const { me } = useAuth();
  const queryClient = useQueryClient();
  const [error, setError] = useState<string>();
  const blocks = useQuery({
    queryKey: ["blocks"],
    enabled: Boolean(me),
    queryFn: async () => (await api.GET("/api/v1/me/blocks")).data ?? [],
  });
  if (!me || me.publicId === publicId || !blocks.data) return null;
  const blocked = blocks.data.some((b) => b.publicId === publicId);

  const toggle = async () => {
    if (!blocked && !window.confirm(t("confirm"))) return;
    setError(undefined);
    const path = { params: { path: { publicId } } };
    const { code } = await attempt(blocked ? api.DELETE("/api/v1/users/{publicId}/block", path) : api.POST("/api/v1/users/{publicId}/block", path));
    if (code) return setError(code);
    void queryClient.invalidateQueries({ queryKey: ["blocks"] });
    void queryClient.invalidateQueries({ queryKey: ["conversations"] });
    void queryClient.invalidateQueries({ queryKey: ["deals"] });
  };

  return (
    <div className="grid justify-items-start gap-1">
      <Button variant="ghost" size="sm" onClick={() => void toggle()}>{blocked ? t("unblock") : t("block")}</Button>
      {blocked ? <p className="text-xs text-muted-foreground">{t("blockedHint")}</p> : null}
      <FormMessage code={error} />
    </div>
  );
}
