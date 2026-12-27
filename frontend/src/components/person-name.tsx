import { useTranslations } from "next-intl";

/** EC41: a deleted account keeps its row with an empty name; show "deleted user" instead. */
export function nameOrDeleted(name: string | undefined, deletedLabel: string): string {
  return name?.trim() ? name : deletedLabel;
}

/** A person's display name, or "deleted user". Works in server and client components. */
export function PersonName({ name }: { name?: string }) {
  const t = useTranslations("Chat");
  return <>{nameOrDeleted(name, t("deletedUser"))}</>;
}
