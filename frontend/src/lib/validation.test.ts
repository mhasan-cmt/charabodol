import { describe, expect, it } from "vitest";
import { tokenExpiresWithin } from "@/lib/auth/session";
import { codeField, normalizePhone, passwordField, phoneField, registerSchema } from "@/lib/validation";

describe("validation", () => {
  it("EC28_banglaDigitCodeIsNormalised", () => {
    expect(codeField.parse("১২৩৪৫৬")).toBe("123456");
    expect(codeField.safeParse("12345").success).toBe(false);
  });

  it("EC28_banglaPhoneIsNormalised", () => {
    expect(normalizePhone("০১৭১২-৩৪৫ ৬৭৮")).toBe("01712345678");
    expect(phoneField.parse("+8801712345678")).toBe("01712345678");
    expect(phoneField.parse("")).toBe("");
    expect(phoneField.safeParse("12345").success).toBe(false);
  });

  it("rejectsPasswordsOverBcryptByteLimit", () => {
    expect(passwordField.safeParse("a".repeat(72)).success).toBe(true);
    expect(passwordField.safeParse("আ".repeat(25)).success).toBe(false); // 75 bytes
    expect(passwordField.safeParse("short").success).toBe(false);
  });

  it("EC42_registerTrimsEmail", () => {
    const parsed = registerSchema.parse({ name: " Rahim ", email: "  a@b.co ", password: "longenough", areaId: "3" });
    expect(parsed).toEqual({ name: "Rahim", email: "a@b.co", password: "longenough", areaId: 3 });
  });
});

describe("session", () => {
  const jwt = (exp: number) => `x.${btoa(JSON.stringify({ exp })).replace(/=+$/, "")}.y`;

  it("detectsTokensAboutToExpire", () => {
    const now = 1_000_000_000_000;
    expect(tokenExpiresWithin(jwt(now / 1000 + 10), 30, now)).toBe(true);
    expect(tokenExpiresWithin(jwt(now / 1000 + 600), 30, now)).toBe(false);
    expect(tokenExpiresWithin("garbage", 30, now)).toBe(true);
  });
});
