"use client";

import { useQuery, useQueryClient } from "@tanstack/react-query";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { FormMessage } from "@/components/form-field";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { selectClass } from "@/components/ui/select-class";
import { api } from "@/lib/api/client";
import { attempt } from "@/lib/api/errors";
import { cn } from "@/lib/utils";

type Kind = "areas" | "species" | "categories";
type Row = Record<string, string | number | boolean | null | undefined> & { id?: number };
type Field = { name: string; type: "text" | "number" | "bool" | "select"; options?: string[] };

const FIELDS: Record<Kind, Field[]> = {
  areas: [
    { name: "slug", type: "text" }, { name: "nameBn", type: "text" }, { name: "nameEn", type: "text" },
    { name: "zone", type: "select", options: ["NORTH", "SOUTH", "EAST", "WEST", "CENTRAL"] },
    { name: "sortOrder", type: "number" }, { name: "active", type: "bool" },
  ],
  species: [
    { name: "slug", type: "text" }, { name: "nameBn", type: "text" }, { name: "nameEn", type: "text" },
    { name: "scientificName", type: "text" },
    { name: "careLevelDefault", type: "select", options: ["EASY", "MODERATE", "EXPERT"] }, { name: "active", type: "bool" },
  ],
  categories: [{ name: "slug", type: "text" }, { name: "nameBn", type: "text" }, { name: "nameEn", type: "text" }],
};

const EMPTY: Record<Kind, Row> = {
  areas: { slug: "", nameBn: "", nameEn: "", zone: "CENTRAL", sortOrder: 0, active: true },
  species: { slug: "", nameBn: "", nameEn: "", scientificName: "", careLevelDefault: "EASY", active: true },
  categories: { slug: "", nameBn: "", nameEn: "" },
};

// Typed paths per kind; the request bodies are the AdminArea/AdminSpecies/AdminArticleCategory schemas.
const PATHS = {
  areas: { list: "/api/v1/admin/areas", one: "/api/v1/admin/areas/{id}", publicKey: ["areas"] },
  species: { list: "/api/v1/admin/species", one: "/api/v1/admin/species/{id}", publicKey: ["species"] },
  categories: { list: "/api/v1/admin/article-categories", one: "/api/v1/admin/article-categories/{id}", publicKey: ["article-categories"] },
} as const;

/** Areas, plants and blog categories. Areas/plants are switched off, not deleted (listings use them). */
export function MasterDataEditor() {
  const t = useTranslations("Admin");
  const [kind, setKind] = useState<Kind>("areas");
  return (
    <div className="grid gap-4">
      <div role="tablist" className="flex gap-1">
        {(["areas", "species", "categories"] as const).map((k) => (
          <button key={k} role="tab" aria-selected={k === kind} onClick={() => setKind(k)}
            className={cn("rounded-full px-3 py-1 text-sm", k === kind ? "bg-primary text-primary-foreground" : "bg-muted")}>
            {t(`tabs.${k}`)}
          </button>
        ))}
      </div>
      <KindEditor key={kind} kind={kind} />
    </div>
  );
}

function KindEditor({ kind }: { kind: Kind }) {
  const queryClient = useQueryClient();
  const paths = PATHS[kind];
  const query = useQuery({
    queryKey: ["admin", "master", kind],
    queryFn: async () => {
      const { data, code } = await attempt(api.GET(paths.list) as Promise<{ data?: Row[]; error?: unknown }>);
      if (!data) throw new Error(code);
      return data;
    },
  });
  const refresh = () => {
    void query.refetch();
    void queryClient.invalidateQueries({ queryKey: paths.publicKey });
  };

  return (
    <div className="grid gap-3">
      <RowForm kind={kind} initial={EMPTY[kind]} onSaved={refresh} isNew />
      <FormMessage code={query.error?.message} />
      {(query.data ?? []).map((row) => (
        <RowForm key={row.id} kind={kind} initial={row} onSaved={refresh} />
      ))}
    </div>
  );
}

function RowForm({ kind, initial, onSaved, isNew }: { kind: Kind; initial: Row; onSaved: () => void; isNew?: boolean }) {
  const t = useTranslations("Admin");
  const [row, setRow] = useState<Row>(initial);
  const [state, setState] = useState<{ busy?: boolean; error?: string; saved?: boolean }>({});
  const set = (name: string, value: Row[string]) => setRow((r) => ({ ...r, [name]: value }));
  const paths = PATHS[kind];

  // The generated client is typed per path; these three share one shape, so the calls go through `any`-free casts.
  const send = (request: Promise<unknown>) => attempt(request as Promise<{ data?: unknown; error?: unknown }>);

  const save = async (e: React.FormEvent) => {
    e.preventDefault();
    setState({ busy: true });
    const body = { ...row, scientificName: row.scientificName || undefined } as never;
    const { code } = isNew
      ? await send(api.POST(paths.list, { body }))
      : await send(api.PUT(paths.one, { params: { path: { id: row.id! } }, body }));
    setState(code ? { error: code } : { saved: true });
    if (code) return;
    if (isNew) setRow(initial);
    onSaved();
  };

  const remove = async () => {
    setState({ busy: true });
    const { code } = await send(api.DELETE("/api/v1/admin/article-categories/{id}", { params: { path: { id: row.id! } } }));
    setState(code ? { error: code } : {});
    if (!code) onSaved();
  };

  return (
    <form onSubmit={(e) => void save(e)} className={cn("grid gap-2 rounded-2xl border p-3", isNew && "border-dashed bg-muted/40")}>
      <div className="grid gap-2 sm:grid-cols-3 lg:grid-cols-6">
        {FIELDS[kind].map((f) => (
          <label key={f.name} className={cn("grid gap-1 text-xs text-muted-foreground", f.type === "bool" && "flex items-center gap-2 self-end")}>
            {f.type === "bool" ? null : t(`fields.${f.name}` as "fields.slug")}
            {f.type === "select" ? (
              <select className={selectClass} value={String(row[f.name] ?? "")} onChange={(e) => set(f.name, e.target.value)}>
                {f.options!.map((o) => <option key={o} value={o}>{o}</option>)}
              </select>
            ) : f.type === "bool" ? (
              <input type="checkbox" checked={Boolean(row[f.name])} onChange={(e) => set(f.name, e.target.checked)} />
            ) : (
              <Input type={f.type === "number" ? "number" : "text"} value={String(row[f.name] ?? "")}
                onChange={(e) => set(f.name, f.type === "number" ? Number(e.target.value) : e.target.value)} />
            )}
            {f.type === "bool" ? t("active") : null}
          </label>
        ))}
      </div>
      <div className="flex flex-wrap items-center gap-2">
        <Button type="submit" size="sm" disabled={state.busy}>{isNew ? t("add") : t("save")}</Button>
        {kind === "categories" && !isNew ? (
          <Button type="button" size="sm" variant="outline" disabled={state.busy} onClick={() => void remove()}>{t("delete")}</Button>
        ) : null}
        {state.saved ? <span className="text-xs text-brand">✓</span> : null}
      </div>
      <FormMessage code={state.error} />
    </form>
  );
}
