import { z } from "zod";
import type { components } from "@/lib/api/schema";

export type ArticleCard = components["schemas"]["ArticleCard"];
export type ArticleDetail = components["schemas"]["ArticleDetail"];
export type ArticleComment = components["schemas"]["ArticleComment"];
export type ArticleCategory = components["schemas"]["ArticleCategoryDto"];
export type TipTapDoc = Record<string, unknown>;

// Mirrors the backend; labels live in messages under `Blog.status.<value>`.
export const ARTICLE_STATUSES = ["DRAFT", "PENDING_REVIEW", "PUBLISHED", "REJECTED", "UNPUBLISHED"] as const;
export const ARTICLE_LANGUAGES = ["bn", "en"] as const;
export const MAX_TAGS = 5;
const MAX_TAG_LENGTH = 30;

/** "a, b ,, a" → ["a", "b"]. Bangla and Latin commas both separate tags. */
export function parseTags(input: string): string[] {
  const seen = new Set<string>();
  for (const raw of input.split(/[,،]/)) {
    const tag = raw.trim();
    if (tag) seen.add(tag);
  }
  return [...seen];
}

// Mirrors CreateArticleRequest/UpdateArticleRequest; the backend stays the authority.
export const articleSchema = z.object({
  language: z.enum(ARTICLE_LANGUAGES),
  title: z.string().trim().min(1, { error: "required" }).max(150, { error: "tooLong" }),
  excerpt: z.string().trim().max(300, { error: "tooLong" }),
  categoryId: z.string(),
  tags: z
    .string()
    .refine((v) => parseTags(v).length <= MAX_TAGS, { error: "tooManyTags" })
    .refine((v) => parseTags(v).every((t) => t.length <= MAX_TAG_LENGTH), { error: "tooLong" }),
});

export type ArticleForm = z.input<typeof articleSchema>;

/** Form values + editor JSON → request body. An empty excerpt asks the backend for an automatic one. */
export function toArticleRequest(v: z.output<typeof articleSchema>, bodyJson: TipTapDoc | undefined) {
  return {
    language: v.language,
    title: v.title,
    excerpt: v.excerpt,
    bodyJson,
    categoryId: v.categoryId ? Number(v.categoryId) : undefined,
    tags: parseTags(v.tags),
  };
}

/** Statuses in which the author's editor saves (others must withdraw/unpublish first, or are read-only). */
export function isEditable(status: ArticleDetail["status"], isAdmin: boolean): boolean {
  if (status === "PENDING_REVIEW") return false;
  if (status === "PUBLISHED") return isAdmin;
  return true;
}

// EC15: same rule as the backend's TextWarnings — Bangla digits folded, separators between digits ignored.
const PHONE = /(?:\+?88)?01[3-9]\d{8}/;
const EMAIL = /[\w.+-]+@[\w-]+\.[\w.-]+/;

export function hasContactInfo(text: string): boolean {
  const ascii = text.replace(/[০-৯]/g, (d) => String(d.charCodeAt(0) - 0x09e6));
  const compact = ascii.replace(/(?<=\d)[\s.-]+(?=\d)/g, "");
  return PHONE.test(compact) || EMAIL.test(ascii);
}
