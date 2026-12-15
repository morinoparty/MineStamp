import { buttonVariants } from "fumadocs-ui/components/ui/button";
import { Popover, PopoverContent, PopoverTrigger } from "fumadocs-ui/components/ui/popover";
import { MarkdownCopyButton } from "fumadocs-ui/layouts/docs/page";
import { ChevronDown, ExternalLink, FileText } from "lucide-react";
import type { ReactNode } from "react";

import type { Locale } from "@/lib/i18n";
import { gitConfig, llmsFullPath } from "@/lib/shared";

import { BrandIcon } from "./brand-icon";

interface PageActionsProps {
    /** content/docs からの相対パス */
    path: string;
    title: string;
    /** 表示中のページの言語。メニューの文言と AI への質問文に使う */
    locale: Locale;
}

// メニューの文言。llms-full.txt は日本語のページだけを含むため、英語のページでもその旨を伝える
const labels = {
    ja: {
        askAi: "AI に質問",
        prompt: (llmsFull: string, title: string, page: string) =>
            `${llmsFull} を読んでください。特に「${title}」のページ (${page}) について質問があります。`,
        chatgpt: "ChatGPT で質問",
        claude: "Claude で質問",
        gemini: "質問文をコピーして Gemini を開く",
        cursor: "Cursor で質問",
        markdown: "全文を Markdown で表示",
        github: "GitHub でこのページを開く",
    },
    en: {
        askAi: "Ask AI",
        prompt: (llmsFull: string, title: string, page: string) =>
            `Read ${llmsFull} (the documentation, written in Japanese). I have a question about the "${title}" page (${page}).`,
        chatgpt: "Ask ChatGPT",
        claude: "Ask Claude",
        gemini: "Copy the prompt and open Gemini",
        cursor: "Ask Cursor",
        markdown: "View all docs as Markdown (Japanese)",
        github: "Open this page on GitHub",
    },
} satisfies Record<Locale, unknown>;

/** ドキュメントの全文をコピーするボタンと、表示中のページについて AI に質問するメニュー */
export function PageActions(props: PageActionsProps) {
    return (
        <div className="not-prose flex flex-row flex-wrap items-center gap-2 border-b pb-6">
            <MarkdownCopyButton markdownUrl={llmsFullPath} />
            <Popover>
                <PopoverTrigger className={buttonVariants({ variant: "secondary", size: "sm", className: "gap-2" })}>
                    {labels[props.locale].askAi}
                    <ChevronDown className="size-3.5 text-fd-muted-foreground" />
                </PopoverTrigger>
                <PopoverContent className="flex flex-col">
                    <AskAiMenu {...props} />
                </PopoverContent>
            </Popover>
        </div>
    );
}

/** メニューの中身。開いたときにブラウザでだけ描画されるため、window を参照してよい */
function AskAiMenu({ path, title, locale }: PageActionsProps) {
    const label = labels[locale];
    const { origin, pathname } = window.location;
    const llmsFullUrl = `${import.meta.env.BASE_URL}${llmsFullPath.slice(1)}`;
    // ほかのページの内容も踏まえて答えられるよう全文を渡し、そのうえで表示中のページを示す
    const prompt = label.prompt(`${origin}${llmsFullUrl}`, title, `${origin}${pathname}`);

    return (
        <>
            <MenuLink
                href={`https://chatgpt.com/?${new URLSearchParams({ prompt, hints: "search" })}`}
                icon={<BrandIcon name="ChatGPT" />}
            >
                {label.chatgpt}
            </MenuLink>
            <MenuLink
                href={`https://claude.ai/new?${new URLSearchParams({ q: prompt })}`}
                icon={<BrandIcon name="Claude" />}
            >
                {label.claude}
            </MenuLink>
            {/* Gemini は URL で質問文を渡せないため、貼り付けてもらう */}
            <MenuLink
                href="https://gemini.google.com/app"
                icon={<BrandIcon name="Gemini" />}
                onClick={() => void navigator.clipboard.writeText(prompt)}
            >
                {label.gemini}
            </MenuLink>
            <MenuLink
                href={`https://cursor.com/link/prompt?${new URLSearchParams({ text: prompt })}`}
                icon={<BrandIcon name="Cursor" />}
            >
                {label.cursor}
            </MenuLink>
            <MenuLink href={llmsFullUrl} icon={<FileText />}>
                {label.markdown}
            </MenuLink>
            <MenuLink
                href={`https://github.com/${gitConfig.user}/${gitConfig.repo}/blob/${gitConfig.branch}/docs/content/docs/${path}`}
                icon={<BrandIcon name="GitHub" />}
            >
                {label.github}
            </MenuLink>
        </>
    );
}

function MenuLink(props: { href: string; icon: ReactNode; onClick?: () => void; children: ReactNode }) {
    return (
        <a
            href={props.href}
            target="_blank"
            rel="noreferrer noopener"
            onClick={props.onClick}
            className="inline-flex items-center gap-2 rounded-lg p-2 text-sm hover:bg-fd-accent hover:text-fd-accent-foreground [&_svg]:size-4"
        >
            {props.icon}
            {props.children}
            <ExternalLink className="ms-auto text-fd-muted-foreground" />
        </a>
    );
}