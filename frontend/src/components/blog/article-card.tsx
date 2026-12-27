import { ArrowRight, BookOpen } from "lucide-react";
import { useFormatter, useLocale, useTranslations } from "next-intl";
import { Link } from "@/i18n/navigation";
import type { ArticleCard as Card } from "@/lib/articles";
import { localName } from "@/lib/listings";
import { cn } from "@/lib/utils";
import { PersonName } from "@/components/person-name";

/**
 * Blog card: cover on top, language pill + category, title, excerpt, "read →". `featured` makes the
 * big lead card. Pass `href` to point elsewhere (the editor, for the author's own list).
 */
export function ArticleCard({ article, href, showStatus, featured }: {
  article: Card;
  href?: string;
  showStatus?: boolean;
  featured?: boolean;
}) {
  const t = useTranslations("Blog");
  const tLang = useTranslations("Language");
  const locale = useLocale();
  const format = useFormatter();
  return (
    <Link
      href={href ?? `/blog/${article.slug}`}
      className="group grid h-full content-start overflow-hidden rounded-2xl border bg-card transition-all duration-300 hover:-translate-y-1 hover:shadow-xl hover:shadow-brand/10"
    >
      <div className={cn("relative overflow-hidden bg-muted", featured ? "aspect-[16/10]" : "aspect-[16/9]")}>
        {article.coverUrl ? (
          // eslint-disable-next-line @next/next/no-img-element -- WebP from storage, already resized
          <img src={article.coverUrl} alt="" loading="lazy" className="size-full object-cover transition-transform duration-500 group-hover:scale-105" />
        ) : (
          <div className="glow-sage grid size-full place-items-center">
            <BookOpen className="size-9 text-brand/60" strokeWidth={1.5} aria-hidden />
          </div>
        )}
        {showStatus && article.status ? (
          <span className="absolute top-2.5 right-2.5 rounded-full bg-night/80 px-2.5 py-0.5 text-xs text-white backdrop-blur">
            {t(`status.${article.status}`)}
          </span>
        ) : null}
      </div>
      <div className={cn("grid content-start gap-2", featured ? "p-6" : "p-4")}>
        <p className="flex flex-wrap items-center gap-2 text-xs text-muted-foreground">
          {article.language ? (
            <span className="rounded-full bg-sage px-2 py-0.5 text-brand-deep">{tLang(article.language as "bn" | "en")}</span>
          ) : null}
          {article.category ? <span className="tracking-wide uppercase">{localName(article.category, locale)}</span> : null}
        </p>
        {/* lang: a Bangla article inside the English UI (and vice versa) gets the right font shaping. */}
        <h3 lang={article.language} className={cn("line-clamp-2 font-medium tracking-tight group-hover:text-brand", featured ? "text-2xl md:text-3xl" : "text-lg")}>
          {article.title}
        </h3>
        {article.excerpt ? (
          <p lang={article.language} className={cn("text-sm text-muted-foreground", featured ? "line-clamp-3" : "line-clamp-2")}>
            {article.excerpt}
          </p>
        ) : null}
        <p className="mt-1 flex items-center justify-between gap-2 text-xs text-muted-foreground">
          <span className="truncate">
            <PersonName name={article.author?.displayName} />
            {article.publishedAt ? ` · ${format.dateTime(new Date(article.publishedAt), { dateStyle: "medium" })}` : null}
          </span>
          <span className="inline-flex shrink-0 items-center gap-1 text-sm text-brand">
            {t("read")}
            <ArrowRight className="size-3.5 transition-transform group-hover:translate-x-0.5" aria-hidden />
          </span>
        </p>
      </div>
    </Link>
  );
}
