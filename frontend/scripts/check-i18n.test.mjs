import { describe, expect, it } from "vitest";
import bn from "../messages/bn.json" with { type: "json" };
import en from "../messages/en.json" with { type: "json" };
import { diffKeys } from "./check-i18n.mjs";

describe("EC30 translation key parity", () => {
  it("EC30_detectsKeysMissingInEitherLocale", () => {
    const res = diffKeys({ a: { b: "x", c: "y" } }, { a: { b: "x" }, d: "z" });
    expect(res).toEqual({ onlyInA: ["a.c"], onlyInB: ["d"] });
  });

  it("EC30_bnAndEnHaveIdenticalKeys", () => {
    expect(diffKeys(bn, en)).toEqual({ onlyInA: [], onlyInB: [] });
  });
});
