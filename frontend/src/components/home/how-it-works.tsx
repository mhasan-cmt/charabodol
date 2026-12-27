import Image from "next/image";
import { Check, CheckCheck, Handshake, MapPin, MessageCircle, Star } from "lucide-react";
import { getFormatter, getTranslations } from "next-intl/server";
import { Reveal } from "@/components/reveal";
import { buttonVariants } from "@/components/ui/button";
import { Link } from "@/i18n/navigation";
import { cn } from "@/lib/utils";

const STEPS = [
  { key: "post", href: "/listings/new", visual: PostVisual },
  { key: "chat", href: "/listings", visual: ChatVisual },
  { key: "handover", href: "/me/deals", visual: HandoverVisual },
] as const;

/** Bordered feature grid: numbered eyebrow, title, three checks, soft button; illustration alternates sides. */
export async function HowItWorks() {
  const [t, format] = await Promise.all([getTranslations("Home.how"), getFormatter()]);
  return (
    <section id="how" className="mx-auto max-w-6xl scroll-mt-28 px-4 py-20">
      <Reveal className="mx-auto mb-12 grid max-w-2xl gap-3 text-center">
        <h2 className="text-3xl md:text-4xl">
          {t.rich("title", { green: (chunks) => <span className="text-brand">{chunks}</span> })}
        </h2>
        <p className="text-muted-foreground">{t("subtitle")}</p>
      </Reveal>
      <div className="overflow-hidden rounded-3xl border">
        {STEPS.map(({ key, href, visual: Visual }, i) => (
          <div key={key} className="grid border-b last:border-b-0 md:grid-cols-2">
            <Reveal className={cn("grid content-center gap-4 p-8 md:p-12", i % 2 === 1 && "md:order-2")}>
              <p className="text-sm text-brand">
                {format.number(i + 1, { minimumIntegerDigits: 2 })} · {t(`${key}.eyebrow`)}
              </p>
              <h3 className="text-2xl md:text-3xl">{t(`${key}.title`)}</h3>
              <p className="text-muted-foreground">{t(`${key}.body`)}</p>
              <ul className="grid gap-2 text-sm">
                {(["a", "b", "c"] as const).map((p) => (
                  <li key={p} className="flex items-center gap-2">
                    <span className="grid size-5 place-items-center rounded-full bg-sage text-brand">
                      <Check className="size-3" strokeWidth={3} aria-hidden />
                    </span>
                    {t(`${key}.${p}`)}
                  </li>
                ))}
              </ul>
              <Link href={href} className={cn(buttonVariants({ variant: "soft", size: "sm" }), "w-fit")}>
                {t(`${key}.cta`)}
              </Link>
            </Reveal>
            <Reveal delay={120} className={cn("p-4 md:border-l md:p-6", i % 2 === 1 && "md:order-1 md:border-l-0 md:border-r")}>
              <div className="glow-sage grid min-h-72 place-items-center rounded-2xl p-6">
                <Visual />
              </div>
            </Reveal>
          </div>
        ))}
      </div>
    </section>
  );
}

// ---- illustrations: small fake UI built from the real component vocabulary ----

async function PostVisual() {
  const t = await getTranslations("Home.how.visual");
  return (
    <div className="animate-float w-60 overflow-hidden rounded-2xl bg-white shadow-xl shadow-black/10">
      {/* Unsplash photo 15RHIb3Cfxs by Jacob Spaccavento (Unsplash License), cropped. */}
      <Image src="/home/money-plant-cutting.webp" alt={t("photoAlt")} width={800} height={600} sizes="240px" className="aspect-[4/3] w-full object-cover" />
      <div className="grid gap-1 p-3">
        <span className="w-fit rounded-full bg-emerald-100 px-2 text-xs text-emerald-900">{t("swap")}</span>
        <span className="font-medium">{t("plant")}</span>
        <span className="flex items-center gap-1 text-xs text-muted-foreground">
          <MapPin className="size-3" aria-hidden />
          {t("area")}
        </span>
      </div>
    </div>
  );
}

async function ChatVisual() {
  const t = await getTranslations("Home.how.visual");
  return (
    <div className="grid w-64 gap-2 rounded-2xl bg-white p-4 text-sm shadow-xl shadow-black/10">
      <p className="flex items-center gap-2 border-b pb-2 font-medium">
        <MessageCircle className="size-4 text-brand" aria-hidden />
        {t("plant")}
      </p>
      <p className="w-fit max-w-[85%] rounded-2xl rounded-bl-sm bg-muted px-3 py-2">{t("msg1")}</p>
      <p className="ml-auto w-fit max-w-[85%] rounded-2xl rounded-br-sm bg-brand px-3 py-2 text-white">{t("msg2")}</p>
      <p className="flex items-center justify-end gap-1 text-xs text-muted-foreground">
        <CheckCheck className="size-3.5 text-brand" aria-hidden />
        {t("seen")}
      </p>
    </div>
  );
}

async function HandoverVisual() {
  const t = await getTranslations("Home.how.visual");
  return (
    <div className="grid w-64 gap-3 rounded-2xl bg-white p-4 text-sm shadow-xl shadow-black/10">
      <div className="flex items-center gap-3">
        <span className="animate-pulse-ring grid size-10 place-items-center rounded-full bg-sage text-brand">
          <Handshake className="size-5" aria-hidden />
        </span>
        <span className="grid">
          <span className="font-medium">{t("handover")}</span>
          <span className="text-xs text-muted-foreground">{t("when")}</span>
        </span>
      </div>
      <div className="h-2 overflow-hidden rounded-full bg-muted">
        <div className="h-full w-full rounded-full bg-brand" />
      </div>
      <div className="flex items-center justify-between">
        <span className="text-xs text-muted-foreground">{t("rated")}</span>
        <span className="flex text-amber-400" aria-hidden>
          {[0, 1, 2, 3, 4].map((i) => <Star key={i} className="size-4 fill-current" />)}
        </span>
      </div>
    </div>
  );
}
