// EC30: fail CI when messages/bn.json and messages/en.json key sets differ.
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

/** Flattens nested message objects into dotted keys. */
export function flattenKeys(obj, prefix = "") {
  return Object.entries(obj).flatMap(([k, v]) =>
    v && typeof v === "object" ? flattenKeys(v, `${prefix}${k}.`) : [`${prefix}${k}`],
  );
}

/** Returns keys present in one locale but missing in the other. */
export function diffKeys(a, b) {
  const ka = new Set(flattenKeys(a));
  const kb = new Set(flattenKeys(b));
  return {
    onlyInA: [...ka].filter((k) => !kb.has(k)),
    onlyInB: [...kb].filter((k) => !ka.has(k)),
  };
}

if (process.argv[1] === fileURLToPath(import.meta.url)) {
  const load = (l) => JSON.parse(readFileSync(new URL(`../messages/${l}.json`, import.meta.url), "utf8"));
  const { onlyInA, onlyInB } = diffKeys(load("bn"), load("en"));
  if (onlyInA.length || onlyInB.length) {
    if (onlyInA.length) console.error(`Missing in en.json: ${onlyInA.join(", ")}`);
    if (onlyInB.length) console.error(`Missing in bn.json: ${onlyInB.join(", ")}`);
    process.exit(1);
  }
  console.log("i18n: bn.json and en.json have identical keys");
}
