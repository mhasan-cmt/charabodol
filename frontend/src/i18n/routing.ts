import { defineRouting } from "next-intl/routing";

export const routing = defineRouting({
  locales: ["bn", "en"],
  defaultLocale: "bn",
  // Bangla is the product default; many Dhaka phones run an English UI, so ignore Accept-Language.
  localeDetection: false,
});
