"use client";

import { ImagePlus, SendHorizontal } from "lucide-react";
import { useTranslations } from "next-intl";
import { useState } from "react";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { MAX_MESSAGE_LENGTH } from "@/lib/chat";

type Props = { onSend: (body: string) => void; onImage: (file: File) => void; disabled?: boolean };

/** Enter sends, Shift+Enter adds a line. Images upload first, then go out as an IMAGE message. */
export function Composer({ onSend, onImage, disabled }: Props) {
  const t = useTranslations("Chat");
  const [text, setText] = useState("");

  const submit = () => {
    const body = text.trim();
    if (!body) return;
    onSend(body);
    setText("");
  };

  return (
    <form
      className="flex items-end gap-2 border-t bg-background p-2"
      onSubmit={(e) => {
        e.preventDefault();
        submit();
      }}
    >
      <label className="cursor-pointer rounded-md p-2 hover:bg-accent" aria-label={t("attachPhoto")}>
        <ImagePlus className="size-5" aria-hidden />
        <input
          type="file"
          accept="image/jpeg,image/png,image/webp"
          className="sr-only"
          disabled={disabled}
          onChange={(e) => {
            const file = e.target.files?.[0];
            e.target.value = "";
            if (file) onImage(file);
          }}
        />
      </label>
      <Textarea
        value={text}
        onChange={(e) => setText(e.target.value)}
        onKeyDown={(e) => {
          if (e.key === "Enter" && !e.shiftKey && !e.nativeEvent.isComposing) {
            e.preventDefault();
            submit();
          }
        }}
        rows={1}
        maxLength={MAX_MESSAGE_LENGTH}
        placeholder={t("placeholder")}
        aria-label={t("placeholder")}
        disabled={disabled}
        className="max-h-32 min-h-10 flex-1 resize-none"
      />
      <Button type="submit" size="icon" disabled={disabled || !text.trim()} aria-label={t("send")}>
        <SendHorizontal />
      </Button>
    </form>
  );
}
