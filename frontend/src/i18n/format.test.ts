import { createFormatter } from "next-intl";
import { describe, expect, it } from "vitest";
import { DISPLAY_TIME_ZONE } from "./format";

// 23:30 UTC on Jan 1 is already 05:30 on Jan 2 in Dhaka (UTC+6).
const instant = new Date("2026-01-01T23:30:00Z");

describe("EC45 display timezone", () => {
  it("EC45_testRunnerUsesNonUtcNonDhakaZone", () => {
    expect(Intl.DateTimeFormat().resolvedOptions().timeZone).toBe("America/New_York");
  });

  it("EC45_formatsInDhakaRegardlessOfHostZone", () => {
    const f = createFormatter({ locale: "en", timeZone: DISPLAY_TIME_ZONE });
    expect(f.dateTime(instant, { dateStyle: "medium", timeStyle: "short", hourCycle: "h23" })).toBe(
      "Jan 2, 2026, 05:30",
    );
  });

  it("EC45_banglaLocaleUsesBanglaDigits", () => {
    const f = createFormatter({ locale: "bn", timeZone: DISPLAY_TIME_ZONE });
    expect(f.dateTime(instant, { day: "numeric" })).toBe("২");
  });
});
