import { Sprout } from "lucide-react";
import { getTranslations } from "next-intl/server";
import { buttonVariants } from "@/components/ui/button";
import { Link } from "@/i18n/navigation";

export default async function NotFound() {
  const t = await getTranslations("NotFound");
  return (
    <main className="mx-auto grid w-full max-w-xl flex-1 content-center justify-items-center gap-4 px-4 py-20 text-center">
      <span className="grid size-14 place-items-center rounded-2xl bg-sage text-brand-deep">
        <Sprout className="size-7" aria-hidden />
      </span>
      <h1 className="text-3xl font-medium tracking-tight">{t("title")}</h1>
      <p className="text-muted-foreground">{t("body")}</p>
      <div className="flex flex-wrap justify-center gap-2">
        <Link href="/" className={buttonVariants()}>{t("home")}</Link>
        <Link href="/listings" className={buttonVariants({ variant: "outline" })}>{t("browse")}</Link>
      </div>
    </main>
  );
}
