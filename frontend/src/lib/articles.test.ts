import { describe, expect, it } from "vitest";
import { articleSchema, hasContactInfo, isEditable, parseTags, toArticleRequest } from "./articles";

describe("parseTags", () => {
  it("splits on Latin and Bangla commas, trims and dedupes", () => {
    expect(parseTags(" rose, ছাদ বাগান ،rose,, ")).toEqual(["rose", "ছাদ বাগান"]);
  });
});

describe("articleSchema", () => {
  const base = { language: "bn" as const, title: "গোলাপ", excerpt: "", categoryId: "", tags: "" };

  it("accepts a minimal draft", () => {
    expect(articleSchema.safeParse(base).success).toBe(true);
  });

  it("limits tags to five", () => {
    expect(articleSchema.safeParse({ ...base, tags: "a,b,c,d,e,f" }).success).toBe(false);
  });

  it("needs a title", () => {
    expect(articleSchema.safeParse({ ...base, title: "  " }).success).toBe(false);
  });
});

describe("toArticleRequest", () => {
  it("maps the category to a number and leaves it out when empty", () => {
    const v = articleSchema.parse({ language: "en", title: "t", excerpt: "", categoryId: "3", tags: "a, b" });
    expect(toArticleRequest(v, undefined)).toMatchObject({ categoryId: 3, tags: ["a", "b"], excerpt: "" });
    expect(toArticleRequest({ ...v, categoryId: "" }, undefined).categoryId).toBeUndefined();
  });
});

describe("isEditable", () => {
  it("locks pending articles, and live ones for non-admins", () => {
    expect(isEditable("DRAFT", false)).toBe(true);
    expect(isEditable("REJECTED", false)).toBe(true);
    expect(isEditable("UNPUBLISHED", false)).toBe(true);
    expect(isEditable("PENDING_REVIEW", true)).toBe(false);
    expect(isEditable("PUBLISHED", false)).toBe(false);
    expect(isEditable("PUBLISHED", true)).toBe(true);
  });
});

describe("EC15_hasContactInfo", () => {
  it("catches phone numbers in Bangla digits with separators, and emails", () => {
    expect(hasContactInfo("ফোন করুন ০১৭১১-২২৩ ৩৪৪")).toBe(true);
    expect(hasContactInfo("+8801911223344")).toBe(true);
    expect(hasContactInfo("mail me@example.com")).toBe(true);
  });

  it("leaves ordinary text alone", () => {
    expect(hasContactInfo("Water it 2 times a week, 15 minutes of sun")).toBe(false);
  });
});
