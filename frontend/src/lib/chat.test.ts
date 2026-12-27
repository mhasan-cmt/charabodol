import { describe, expect, it } from "vitest";
import { mergeMessages, systemKey, webSocketUrl } from "./chat";

describe("mergeMessages", () => {
  it("de-duplicates by id and keeps oldest → newest", () => {
    const merged = mergeMessages([{ id: 2, body: "b" }, { id: 1, body: "a" }], [{ id: 3, body: "c" }, { id: 2, body: "b2" }]);
    expect(merged.map((m) => [m.id, m.body])).toEqual([[1, "a"], [2, "b2"], [3, "c"]]);
  });

  it("starts from nothing", () => {
    expect(mergeMessages(undefined, [{ id: 5 }])).toHaveLength(1);
  });
});

describe("systemKey", () => {
  it("uses the code when translated, else a generic line", () => {
    const known = (k: string) => k === "system.DEAL_ACCEPTED";
    expect(systemKey("DEAL_ACCEPTED", known)).toBe("system.DEAL_ACCEPTED");
    expect(systemKey("SOMETHING_NEW", known)).toBe("system.UNKNOWN");
  });
});

describe("webSocketUrl", () => {
  it("derives from an absolute API base", () => {
    expect(webSocketUrl("http://localhost:8080")).toBe("ws://localhost:8080/ws");
    expect(webSocketUrl("https://api.example.com/")).toBe("wss://api.example.com/ws");
  });

  it("falls back to the page's host behind a same-origin proxy", () => {
    expect(webSocketUrl("", { protocol: "https:", host: "plants.example" })).toBe("wss://plants.example/ws");
  });
});
