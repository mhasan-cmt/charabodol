import path from "node:path";
import { defineConfig } from "vitest/config";

// EC45: run tests in a zone that is neither UTC nor Dhaka to surface zone bugs.
process.env.TZ = "America/New_York";

export default defineConfig({
  resolve: { alias: { "@": path.resolve(import.meta.dirname, "src") } },
  test: {
    include: ["src/**/*.test.{ts,tsx}", "scripts/**/*.test.mjs"],
  },
});
