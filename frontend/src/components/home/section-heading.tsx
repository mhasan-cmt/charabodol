import { ArrowRight } from "lucide-react";
import { Reveal } from "@/components/reveal";
import { buttonVariants } from "@/components/ui/button";
import { Link } from "@/i18n/navigation";

type Href = React.ComponentProps<typeof Link>["href"];

/** Eyebrow + large title on the left, a soft "see all →" button on the right. */
export function SectionHeading({ eyebrow, title, action }: {
  eyebrow: string;
  title: string;
  action?: { href: Href; label: string };
}) {
  return (
    <Reveal className="mb-8 flex flex-wrap items-end justify-between gap-4">
      <div className="grid gap-2">
        <p className="text-sm text-brand">{eyebrow}</p>
        <h2 className="text-3xl md:text-4xl">{title}</h2>
      </div>
      {action ? (
        <Link href={action.href} className={buttonVariants({ variant: "soft" })}>
          {action.label}
          <ArrowRight aria-hidden />
        </Link>
      ) : null}
    </Reveal>
  );
}
