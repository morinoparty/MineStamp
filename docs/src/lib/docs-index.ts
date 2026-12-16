import type { SerializedPageTree } from "fumadocs-core/source/client";

import { i18n, type Locale } from "./i18n";
import { docsIndexUrl } from "./shared";
import { source } from "./source";

export interface DocsIndexPage {
    path: string;
    title?: string;
    description?: string;
}

// 言語ごとのページツリーと、スラッグ (`/` 区切り、言語のセグメントを除く) からページへの対応
export interface DocsIndex {
    trees: Record<Locale, SerializedPageTree>;
    pages: Record<Locale, Record<string, DocsIndexPage>>;
}

// fumadocs-mdx の meta ファイルとページ一覧はサーバー (プリレンダー) でしか読めず、ブラウザの source は空になる
// そのためサーバーで組み立てた索引を api/docs.json として書き出し、ブラウザではそれを読む
let built: Promise<DocsIndex> | undefined;
let fetched: Promise<DocsIndex> | undefined;

async function buildLocale(locale: Locale) {
    return {
        tree: await source.serializePageTree(source.getPageTree(locale)),
        pages: Object.fromEntries(
            source
                .getPages(locale)
                .map((page) => [
                    page.slugs.join("/"),
                    { path: page.path, title: page.data.title, description: page.data.description },
                ]),
        ),
    };
}

export function buildDocsIndex(): Promise<DocsIndex> {
    built ??= (async () => {
        const entries = await Promise.all(
            i18n.languages.map(async (locale) => [locale, await buildLocale(locale)] as const),
        );
        return {
            trees: Object.fromEntries(entries.map(([locale, v]) => [locale, v.tree])) as DocsIndex["trees"],
            pages: Object.fromEntries(entries.map(([locale, v]) => [locale, v.pages])) as DocsIndex["pages"],
        };
    })();
    return built;
}

export function loadDocsIndex(): Promise<DocsIndex> {
    if (import.meta.env.SSR) return buildDocsIndex();

    fetched ??= fetch(docsIndexUrl)
        .then((res) => {
            if (!res.ok) throw new Error(`failed to fetch ${docsIndexUrl}: ${res.status}`);
            return res.json() as Promise<DocsIndex>;
        })
        .catch((error: unknown) => {
            // 失敗した結果は残さず、次の遷移で取り直す
            fetched = undefined;
            throw error;
        });
    return fetched;
}