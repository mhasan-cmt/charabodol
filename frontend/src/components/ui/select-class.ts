// Native <select> styling matching <Input>. A plain module (not "use client") so server components can use it too.
export const selectClass =
  "h-10 w-full rounded-xl border border-input bg-background px-3 text-base outline-none focus-visible:border-ring focus-visible:ring-3 focus-visible:ring-ring/50 md:text-sm aria-invalid:border-destructive";
