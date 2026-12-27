"use client";

import { EditorContent, useEditor, useEditorState } from "@tiptap/react";
import StarterKit from "@tiptap/starter-kit";
import {
  Bold,
  Heading2,
  Heading3,
  Italic,
  Link as LinkIcon,
  List,
  ListOrdered,
  Quote,
  Redo,
  Strikethrough,
  Underline,
  Undo,
} from "lucide-react";
import { useTranslations } from "next-intl";
import type { TipTapDoc } from "@/lib/articles";
import { cn } from "@/lib/utils";

// Only what the backend renders (EC33): h2–h4, lists, quotes, code, links, basic marks.
const extensions = [
  StarterKit.configure({
    heading: { levels: [2, 3, 4] },
    link: { openOnClick: false, autolink: true, protocols: ["http", "https", "mailto"], defaultProtocol: "https" },
  }),
];

type Props = { initial?: TipTapDoc; onChange: (doc: TipTapDoc) => void; disabled?: boolean; labelledBy?: string };

export function RichTextEditor({ initial, onChange, disabled, labelledBy }: Props) {
  const t = useTranslations("ArticleEditor.toolbar");
  const editor = useEditor({
    extensions,
    content: initial,
    editable: !disabled,
    immediatelyRender: false, // SSR-safe
    editorProps: {
      attributes: {
        class: "article-body min-h-64 rounded-b-lg border border-t-0 p-3 focus:outline-none",
        ...(labelledBy ? { "aria-labelledby": labelledBy } : {}),
      },
    },
    onUpdate: ({ editor: e }) => onChange(e.getJSON() as TipTapDoc),
  });
  const active = useEditorState({
    editor,
    selector: ({ editor: e }) => ({
      h2: e?.isActive("heading", { level: 2 }) ?? false,
      h3: e?.isActive("heading", { level: 3 }) ?? false,
      bold: e?.isActive("bold") ?? false,
      italic: e?.isActive("italic") ?? false,
      underline: e?.isActive("underline") ?? false,
      strike: e?.isActive("strike") ?? false,
      bullet: e?.isActive("bulletList") ?? false,
      ordered: e?.isActive("orderedList") ?? false,
      quote: e?.isActive("blockquote") ?? false,
      link: e?.isActive("link") ?? false,
    }),
  });
  if (!editor) return <div className="min-h-72 rounded-lg border" aria-hidden />;
  const chain = () => editor.chain().focus();

  const setLink = () => {
    if (active?.link) return void chain().unsetLink().run();
    const url = window.prompt(t("linkPrompt"))?.trim();
    if (url) chain().extendMarkRange("link").setLink({ href: url }).run();
  };

  const buttons: [string, React.ComponentType<{ className?: string }>, boolean | undefined, () => void][] = [
    ["h2", Heading2, active?.h2, () => chain().toggleHeading({ level: 2 }).run()],
    ["h3", Heading3, active?.h3, () => chain().toggleHeading({ level: 3 }).run()],
    ["bold", Bold, active?.bold, () => chain().toggleBold().run()],
    ["italic", Italic, active?.italic, () => chain().toggleItalic().run()],
    ["underline", Underline, active?.underline, () => chain().toggleUnderline().run()],
    ["strike", Strikethrough, active?.strike, () => chain().toggleStrike().run()],
    ["bulletList", List, active?.bullet, () => chain().toggleBulletList().run()],
    ["orderedList", ListOrdered, active?.ordered, () => chain().toggleOrderedList().run()],
    ["quote", Quote, active?.quote, () => chain().toggleBlockquote().run()],
    ["link", LinkIcon, active?.link, setLink],
    ["undo", Undo, undefined, () => chain().undo().run()],
    ["redo", Redo, undefined, () => chain().redo().run()],
  ];

  return (
    <div>
      <div role="toolbar" aria-label={t("label")} className="flex flex-wrap gap-1 rounded-t-lg border bg-muted p-1">
        {buttons.map(([key, Icon, pressed, run]) => (
          <button
            key={key}
            type="button"
            disabled={disabled}
            onClick={run}
            aria-label={t(key as "bold")}
            aria-pressed={pressed}
            className={cn("rounded p-2 hover:bg-background disabled:opacity-50", pressed && "bg-background text-primary")}
          >
            <Icon className="size-4" />
          </button>
        ))}
      </div>
      <EditorContent editor={editor} />
    </div>
  );
}
