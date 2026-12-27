import { z } from "zod";

// Error messages are keys under `Validation` in messages/*.json, translated by <FormField>.
// Rules mirror the backend DTOs; the backend stays the authority.

const BANGLA_ZERO = 0x09e6;

/** EC28: ০-৯ → 0-9. */
export function normalizeDigits(value: string): string {
  return value.replace(/[০-৯]/g, (d) => String(d.charCodeAt(0) - BANGLA_ZERO));
}

export function normalizePhone(value: string): string {
  const p = normalizeDigits(value).replace(/[\s-]/g, "");
  return p.startsWith("+88") ? p.slice(3) : p;
}

const PASSWORD_MAX_BYTES = 72; // bcrypt limit; Bangla letters are 3 bytes each

export const emailField = z.string().trim().min(1, { error: "required" }).pipe(z.email({ error: "email" }));

export const passwordField = z
  .string()
  .min(8, { error: "passwordShort" })
  .refine((v) => new TextEncoder().encode(v).length <= PASSWORD_MAX_BYTES, { error: "passwordLong" });

export const codeField = z
  .string()
  .trim()
  .transform(normalizeDigits)
  .pipe(z.string().regex(/^\d{6}$/, { error: "code" }));

export const phoneField = z
  .string()
  .trim()
  .transform(normalizePhone)
  .pipe(z.string().regex(/^(01[3-9]\d{8})?$/, { error: "phone" }));

export const nameField = z.string().trim().min(1, { error: "required" }).max(50, { error: "tooLong" });

export const areaField = z.coerce.number<string>({ error: "required" }).int().positive({ error: "required" });

export const loginSchema = z.object({ email: emailField, password: z.string().min(1, { error: "required" }) });

export const registerSchema = z.object({
  name: nameField,
  email: emailField,
  password: passwordField,
  areaId: areaField,
});

export const verifySchema = z.object({ email: emailField, code: codeField });

export const emailSchema = z.object({ email: emailField });

export const resetSchema = z.object({ email: emailField, code: codeField, newPassword: passwordField });

export const profileSchema = z.object({
  displayName: nameField,
  bio: z.string().trim().max(300, { error: "tooLong" }),
  areaId: areaField,
  phone: phoneField,
  locale: z.enum(["bn", "en"]),
});
