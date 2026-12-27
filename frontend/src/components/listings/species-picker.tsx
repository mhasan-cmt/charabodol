"use client";

import { Check, Leaf, Plus, Search, X } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useId, useMemo, useState } from "react";
import { type Species, localName } from "@/lib/listings";
import { useSpecies } from "@/lib/master-data/species";
import { searchSpecies } from "@/lib/species-search";
import { cn } from "@/lib/utils";

const MAX_WANTED = 10;

type ComboProps = {
  /** id for the <input>, so a <label htmlFor> points at it. */
  id?: string;
  invalid?: boolean;
  describedBy?: string;
  exclude?: ReadonlySet<number>;
  onPick: (s: Species) => void;
  /** Offer "use what I typed" when the plant isn't in the list. */
  onPickOther?: (text: string) => void;
  autoFocus?: boolean;
};

/** Type-to-search over the species list (Bangla or English). Popular plants show before typing. */
function SpeciesCombobox({ id, invalid, describedBy, exclude, onPick, onPickOther, autoFocus }: ComboProps) {
  const t = useTranslations("Listing");
  const locale = useLocale();
  const listId = useId();
  const { data: all = [] } = useSpecies();
  const [query, setQuery] = useState("");
  const [open, setOpen] = useState(false);
  const [active, setActive] = useState(0);

  const matches = useMemo(() => searchSpecies(all, query, 8, exclude), [all, query, exclude]);
  const typed = query.trim();
  const options = [...matches.map((s) => ({ kind: "species" as const, s })), ...(onPickOther && typed ? [{ kind: "other" as const }] : [])];

  const choose = (i: number) => {
    const o = options[i];
    if (!o) return;
    if (o.kind === "species") onPick(o.s);
    else onPickOther?.(typed);
    setQuery("");
    setActive(0);
  };

  const onKeyDown = (e: React.KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "ArrowDown") {
      e.preventDefault();
      setOpen(true);
      setActive((a) => Math.min(a + 1, options.length - 1));
    } else if (e.key === "ArrowUp") {
      e.preventDefault();
      setActive((a) => Math.max(a - 1, 0));
    } else if (e.key === "Enter" && open && options.length > 0) {
      e.preventDefault(); // don't submit the form
      choose(active);
    } else if (e.key === "Escape") {
      setOpen(false);
    }
  };

  return (
    <div className="relative">
      <Search className="pointer-events-none absolute top-1/2 left-3 size-4 -translate-y-1/2 text-muted-foreground" aria-hidden />
      <input
        id={id}
        role="combobox"
        aria-expanded={open}
        aria-controls={listId}
        aria-autocomplete="list"
        aria-activedescendant={open && options[active] ? `${listId}-${active}` : undefined}
        aria-invalid={invalid}
        aria-describedby={describedBy}
        autoComplete="off"
        autoFocus={autoFocus}
        placeholder={t("searchSpecies")}
        value={query}
        onChange={(e) => {
          setQuery(e.target.value);
          setActive(0);
          setOpen(true);
        }}
        onFocus={() => setOpen(true)}
        onBlur={() => setOpen(false)}
        onKeyDown={onKeyDown}
        className="h-11 w-full rounded-xl border border-input bg-background pr-3 pl-9 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 aria-invalid:border-destructive md:text-sm"
      />
      {open && options.length > 0 ? (
        <ul id={listId} role="listbox" className="absolute z-20 mt-1 max-h-72 w-full overflow-y-auto rounded-xl border bg-popover p-1 shadow-xl shadow-black/10">
          {!typed ? <li role="presentation" className="px-3 pt-1 pb-0.5 text-xs text-muted-foreground">{t("popularPlants")}</li> : null}
          {options.map((o, i) => (
            <li
              key={o.kind === "species" ? o.s.id : "other"}
              id={`${listId}-${i}`}
              role="option"
              aria-selected={i === active}
              // mousedown, not click: keeps focus in the input so blur doesn't close the list first
              onMouseDown={(e) => {
                e.preventDefault();
                choose(i);
              }}
              onMouseEnter={() => setActive(i)}
              className={cn("flex cursor-pointer items-center gap-2 rounded-lg px-3 py-2 text-sm", i === active && "bg-sage text-brand-deep")}
            >
              {o.kind === "species" ? (
                <>
                  <Leaf className="size-4 shrink-0 text-brand" aria-hidden />
                  <span className="font-medium">{localName(o.s, locale)}</span>
                  <span className="truncate text-xs text-muted-foreground">{locale === "bn" ? o.s.nameEn : o.s.nameBn}</span>
                </>
              ) : (
                <>
                  <Plus className="size-4 shrink-0" aria-hidden />
                  <span>{t("useTyped", { name: typed })}</span>
                </>
              )}
            </li>
          ))}
        </ul>
      ) : null}
      {open && typed && options.length === 0 ? (
        <p className="absolute z-20 mt-1 w-full rounded-xl border bg-popover p-3 text-sm text-muted-foreground shadow-lg">{t("noPlantMatch")}</p>
      ) : null}
    </div>
  );
}

type PickerProps = {
  /** Selected species id as a string, "other", or "" (the form's speciesChoice). */
  choice: string;
  otherText: string;
  otherValue: string;
  onChange: (choice: string, otherText: string) => void;
  field: { id: string; "aria-invalid": boolean; "aria-describedby"?: string };
};

/** One plant: search and pick, or keep a typed name when it isn't in the list. Shows the pick as a card. */
export function SpeciesPicker({ choice, otherText, otherValue, onChange, field }: PickerProps) {
  const t = useTranslations("Listing");
  const locale = useLocale();
  const { data: all = [] } = useSpecies();
  const [editing, setEditing] = useState(false);
  const picked = choice && choice !== otherValue ? all.find((s) => String(s.id) === choice) : undefined;
  const label = picked ? localName(picked, locale) : choice === otherValue ? otherText : "";

  if (label && !editing) {
    return (
      <div className="flex items-center justify-between gap-3 rounded-xl border border-brand/30 bg-sage/60 px-3 py-2">
        <span className="flex min-w-0 items-center gap-2">
          <Check className="size-4 shrink-0 text-brand" aria-hidden />
          <span className="truncate font-medium text-brand-deep">{label}</span>
          {picked ? <span className="truncate text-xs text-muted-foreground">{locale === "bn" ? picked.nameEn : picked.nameBn}</span> : null}
        </span>
        <button type="button" className="shrink-0 text-sm text-brand underline" onClick={() => setEditing(true)}>
          {t("changePlant")}
        </button>
      </div>
    );
  }
  return (
    <SpeciesCombobox
      id={field.id}
      invalid={field["aria-invalid"]}
      describedBy={field["aria-describedby"]}
      autoFocus={editing}
      onPick={(s) => {
        onChange(String(s.id), "");
        setEditing(false);
      }}
      onPickOther={(text) => {
        onChange(otherValue, text);
        setEditing(false);
      }}
    />
  );
}

/** Several plants (what you'd like in return): chips you can remove, search to add, quick picks to tap. */
export function WantedSpeciesPicker({ value, onChange, labelledBy, offeredId }: {
  value: string[];
  onChange: (ids: string[]) => void;
  labelledBy: string;
  /** The plant being given away: never suggested as something you'd want back. */
  offeredId?: number;
}) {
  const t = useTranslations("Listing");
  const locale = useLocale();
  const { data: all = [] } = useSpecies();
  const chosen = useMemo(() => new Set([...value.map(Number), ...(offeredId ? [offeredId] : [])]), [value, offeredId]);
  const byId = new Map(all.map((s) => [s.id, s]));
  const full = value.length >= MAX_WANTED;
  const add = (s: Species) => !full && onChange([...value, String(s.id)]);
  const quick = searchSpecies(all, "", 6, chosen);

  return (
    <div className="grid gap-3" role="group" aria-labelledby={labelledBy}>
      {value.length > 0 ? (
        <ul className="flex flex-wrap gap-2" aria-label={t("wantedChosen", { count: value.length })}>
          {value.map((id) => {
            const s = byId.get(Number(id));
            const name = s ? localName(s, locale) : id;
            return (
              <li key={id}>
                <span className="inline-flex items-center gap-1 rounded-full bg-brand py-1 pr-1 pl-3 text-sm text-white">
                  {name}
                  <button
                    type="button"
                    aria-label={t("removeWanted", { name })}
                    onClick={() => onChange(value.filter((v) => v !== id))}
                    className="grid size-6 place-items-center rounded-full hover:bg-white/20"
                  >
                    <X className="size-3.5" aria-hidden />
                  </button>
                </span>
              </li>
            );
          })}
        </ul>
      ) : null}
      {full ? (
        <p className="text-xs text-muted-foreground">{t("wantedFull", { max: MAX_WANTED })}</p>
      ) : (
        <>
          <SpeciesCombobox exclude={chosen} onPick={add} />
          {quick.length > 0 ? (
            <div className="flex flex-wrap gap-2">
              {quick.map((s) => (
                <button
                  key={s.id}
                  type="button"
                  onClick={() => add(s)}
                  className="inline-flex items-center gap-1 rounded-full border px-3 py-1 text-sm transition-colors hover:border-brand hover:bg-sage hover:text-brand-deep"
                >
                  <Plus className="size-3.5" aria-hidden />
                  {localName(s, locale)}
                </button>
              ))}
            </div>
          ) : null}
        </>
      )}
    </div>
  );
}
