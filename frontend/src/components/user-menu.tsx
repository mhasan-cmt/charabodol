"use client";

import { Menu } from "@base-ui/react/menu";
import { BookOpen, ChevronDown, Handshake, Leaf, LogOut, PenLine, Plus, ShieldCheck, Sprout, UserRound } from "lucide-react";
import { useTranslations } from "next-intl";
import { useSyncExternalStore } from "react";
import { Avatar } from "@/components/avatar";
import { MessagesLink } from "@/components/chat/messages-link";
import { NotificationsLink } from "@/components/notifications/notifications-link";
import { buttonVariants } from "@/components/ui/button";
import { Link, useRouter } from "@/i18n/navigation";
import { useAuth } from "@/lib/auth/auth-context";
import { cn } from "@/lib/utils";

const itemClass =
  "flex cursor-default items-center gap-3 rounded-lg px-3 py-2 text-sm outline-none select-none data-highlighted:bg-sage data-highlighted:text-brand-deep";

const noop = () => () => {};

/** False on the server and during hydration, true after — keeps the first client render identical to the HTML. */
function useHydrated() {
  return useSyncExternalStore(noop, () => true, () => false);
}

export function UserMenu() {
  const t = useTranslations("Header");
  const router = useRouter();
  const { status, me, signOut } = useAuth();
  const hydrated = useHydrated();

  if (!hydrated || status === "loading") return <span className="h-10 w-28" aria-hidden />;
  if (status === "anonymous" || !me) {
    return (
      <div className="flex items-center gap-1">
        {/* Phones have room for one button: log in (the login page links to sign-up). */}
        <Link href="/login" className={cn(buttonVariants({ size: "sm" }), "rounded-full sm:hidden")}>
          {t("login")}
        </Link>
        <Link href="/login" className={cn(buttonVariants({ variant: "ghost", size: "sm" }), "hidden sm:inline-flex group-data-[hero=true]/header:text-white group-data-[hero=true]/header:hover:bg-white/10")}>
          {t("login")}
        </Link>
        <Link href="/register" className={cn(buttonVariants({ size: "sm" }), "hidden rounded-full sm:inline-flex")}>
          {t("register")}
        </Link>
      </div>
    );
  }

  const links = [
    { href: "/me/listings", label: t("myListings"), icon: Leaf },
    { href: "/me/deals", label: t("myDeals"), icon: Handshake },
    { href: "/me/articles", label: t("myArticles"), icon: BookOpen },
    { href: "/me/articles/new", label: t("write"), icon: PenLine },
    { href: "/settings/profile", label: t("profile"), icon: UserRound },
    ...(me.role === "ADMIN" ? [{ href: "/admin", label: t("admin"), icon: ShieldCheck }] : []),
  ];

  return (
    // data-signed-in: the header hides the logo wordmark on phones so these icons fit.
    <div data-signed-in className="flex items-center gap-1">
      <Link href="/listings/new" className={cn(buttonVariants({ size: "sm" }), "hidden rounded-full sm:inline-flex")}>
        <Plus aria-hidden />
        {t("post")}
      </Link>
      <MessagesLink />
      <NotificationsLink />
      <Menu.Root>
        <Menu.Trigger
          aria-label={t("account")}
          className="flex items-center gap-1 rounded-full p-1 pr-2 transition-colors hover:bg-muted group-data-[hero=true]/header:hover:bg-white/10"
        >
          <Avatar url={me.avatarUrl} name={me.displayName} className="size-8 text-sm text-foreground ring-2 ring-white" />
          <ChevronDown className="size-4 opacity-70" aria-hidden />
        </Menu.Trigger>
        <Menu.Portal>
          <Menu.Positioner sideOffset={10} align="end" className="z-[60]">
            <Menu.Popup className="w-64 origin-(--transform-origin) rounded-2xl border bg-popover p-2 text-popover-foreground shadow-xl shadow-black/10 transition-[transform,opacity] data-ending-style:scale-95 data-ending-style:opacity-0 data-starting-style:scale-95 data-starting-style:opacity-0">
              <div className="flex items-center gap-3 px-3 py-2">
                <Avatar url={me.avatarUrl} name={me.displayName} className="size-10" />
                <span className="grid min-w-0">
                  <span className="truncate font-medium">{me.displayName}</span>
                  <span className="truncate text-xs text-muted-foreground">{me.email}</span>
                </span>
              </div>
              <Menu.Separator className="my-1 h-px bg-border" />
              <Menu.LinkItem render={<Link href="/listings/new" />} className={cn(itemClass, "sm:hidden")}>
                <Sprout className="size-4" aria-hidden />
                {t("post")}
              </Menu.LinkItem>
              {links.map(({ href, label, icon: Icon }) => (
                <Menu.LinkItem key={href} render={<Link href={href} />} className={itemClass}>
                  <Icon className="size-4" aria-hidden />
                  {label}
                </Menu.LinkItem>
              ))}
              <Menu.Separator className="my-1 h-px bg-border" />
              <Menu.Item
                className={itemClass}
                onClick={async () => {
                  await signOut();
                  router.push("/");
                }}
              >
                <LogOut className="size-4" aria-hidden />
                {t("logout")}
              </Menu.Item>
            </Menu.Popup>
          </Menu.Positioner>
        </Menu.Portal>
      </Menu.Root>
    </div>
  );
}

/** Shown to logged-in users who haven't verified yet — ✅ actions will be refused until they do. */
export function VerifyBanner() {
  const t = useTranslations("Header");
  const { me } = useAuth();
  if (!me || me.emailVerified) return null;
  return (
    <div className="mx-auto mt-2 max-w-6xl rounded-xl bg-sage px-4 py-2 text-center text-sm text-brand-deep" role="status">
      {t("unverified")}{" "}
      <Link href={{ pathname: "/verify", query: { email: me.email ?? "" } }} className="font-medium underline">
        {t("verifyNow")}
      </Link>
    </div>
  );
}
