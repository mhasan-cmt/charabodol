"use client";

import { useTranslations } from "next-intl";
import { useId } from "react";
import { Label } from "@/components/ui/label";
import type en from "../../messages/en.json";

// Codes arrive as plain strings (zod messages / API codes); unknown ones fall back to a generic text.
type ValidationKey = keyof (typeof en)["Validation"];
type ErrorKey = keyof (typeof en)["Errors"];

type Props = {
  label: React.ReactNode;
  /** A `Validation.*` key (zod message) — translated here. */
  error?: string;
  hint?: string;
  children: (field: { id: string; "aria-invalid": boolean; "aria-describedby"?: string }) => React.ReactNode;
};

export function FormField({ label, error, hint, children }: Props) {
  const t = useTranslations("Validation");
  const id = useId();
  const describedBy = error ? `${id}-error` : hint ? `${id}-hint` : undefined;
  return (
    <div className="grid gap-1.5">
      <Label htmlFor={id}>{label}</Label>
      {children({ id, "aria-invalid": Boolean(error), "aria-describedby": describedBy })}
      {error ? (
        <p id={`${id}-error`} className="text-sm text-destructive">
          {t.has(error as ValidationKey) ? t(error as ValidationKey) : t("invalid")}
        </p>
      ) : hint ? (
        <p id={`${id}-hint`} className="text-sm text-muted-foreground">
          {hint}
        </p>
      ) : null}
    </div>
  );
}

/** Server error / success banner under a form. */
export function FormMessage({ code, tone = "error" }: { code?: string; tone?: "error" | "success" }) {
  const t = useTranslations("Errors");
  if (!code) return null;
  const text = tone === "error" ? (t.has(code as ErrorKey) ? t(code as ErrorKey) : t("UNKNOWN")) : code;
  return (
    <p role={tone === "error" ? "alert" : "status"} className={tone === "error" ? "text-sm text-destructive" : "text-sm text-primary"}>
      {text}
    </p>
  );
}
