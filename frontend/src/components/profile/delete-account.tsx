"use client";

import { useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { FormField, FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { useRouter } from "@/i18n/navigation";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { useAuth } from "@/lib/auth/auth-context";
import { setAccessToken } from "@/lib/auth/session";

/** EC41: delete my account. Hidden behind a toggle, asks for the password again. */
export function DeleteAccount() {
  const t = useTranslations("Account");
  const { me } = useAuth();
  const router = useRouter();
  const queryClient = useQueryClient();
  const [open, setOpen] = useState(false);
  const [password, setPassword] = useState("");
  const [deleteArticles, setDeleteArticles] = useState(false);
  const [state, setState] = useState<{ busy?: boolean; error?: string }>({});
  if (!me) return null;

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setState({ busy: true });
    const { code } = await attempt(api.DELETE("/api/v1/me", { body: { password, deleteArticles } }));
    if (code) return setState({ error: code });
    // The server already ended every session; just forget everything locally.
    setAccessToken(null);
    queryClient.clear();
    router.replace("/");
  };

  return (
    <section className="mt-12 grid gap-3 rounded-2xl border border-destructive/30 p-4">
      {open ? (
        <form className="grid gap-3" onSubmit={(e) => void submit(e)}>
          <h2 className="text-lg font-medium text-destructive">{t("title")}</h2>
          <p className="text-sm text-muted-foreground">{t("intro")}</p>
          <FormField label={t("password")}>
            {(f) => <Input {...f} type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} />}
          </FormField>
          <label className="flex items-start gap-2 text-sm">
            <input type="checkbox" className="mt-1" checked={deleteArticles} onChange={(e) => setDeleteArticles(e.target.checked)} />
            {t("deleteArticles")}
          </label>
          <Button type="submit" variant="destructive" disabled={state.busy || !password} className="w-fit">
            {t("confirm")}
          </Button>
          <FormMessage code={state.error} />
        </form>
      ) : (
        <button type="button" className="w-fit text-sm text-destructive underline" onClick={() => setOpen(true)}>
          {t("open")}
        </button>
      )}
    </section>
  );
}
