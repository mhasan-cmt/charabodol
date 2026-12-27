"use client";

import { PlayCircle, X } from "lucide-react";
import { useLocale, useTranslations } from "next-intl";
import { useRef } from "react";
import { siteConfig, siteName } from "@/config/site";

/**
 * "Watch how it works" button in the hero. Opens a native <dialog> with the guide video; nothing
 * is downloaded until it opens (preload="none"), and closing it stops playback.
 */
export function GuideVideo() {
  const t = useTranslations("Home.guide");
  const locale = useLocale();
  const dialog = useRef<HTMLDialogElement>(null);
  const video = useRef<HTMLVideoElement>(null);

  const open = () => {
    dialog.current?.showModal();
    void video.current?.play().catch(() => undefined); // autoplay can be refused; controls stay usable
  };

  return (
    <>
      <button
        type="button"
        onClick={open}
        className="animate-fade-up inline-flex items-center gap-2 rounded-full bg-white px-5 py-2.5 font-medium text-brand-deep shadow-lg shadow-black/20 transition-colors [animation-delay:360ms] hover:bg-sage"
      >
        <PlayCircle className="size-5" aria-hidden />
        {t("watch")}
      </button>
      <dialog
        ref={dialog}
        aria-label={t("title", { name: siteName(locale) })}
        onClose={() => video.current?.pause()}
        onClick={(e) => e.target === dialog.current && dialog.current?.close()} // click on the backdrop
        className="m-auto w-[min(100vw-2rem,64rem)] overflow-visible bg-transparent p-0 backdrop:bg-black/80"
      >
        <div className="relative">
          <button
            type="button"
            onClick={() => dialog.current?.close()}
            aria-label={t("close")}
            className="absolute -top-11 right-0 grid size-9 place-items-center rounded-full bg-white/15 text-white hover:bg-white/30"
          >
            <X className="size-5" aria-hidden />
          </button>
          <video
            ref={video}
            className="aspect-video w-full rounded-2xl bg-black"
            src={siteConfig.guideVideo}
            poster={siteConfig.guidePoster}
            controls
            playsInline
            preload="none"
          >
            <track kind="captions" srcLang="bn" label="বাংলা" src={siteConfig.guideCaptions} default />
          </video>
        </div>
      </dialog>
    </>
  );
}
