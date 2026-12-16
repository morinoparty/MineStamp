import { createFileRoute, notFound } from "@tanstack/react-router";
import { DocsBody, DocsDescription, DocsPage, DocsTitle } from "fumadocs-ui/layouts/docs/page";
import { Suspense, use } from "react";

import { useMDXComponents } from "@/components/mdx";
import { PageActions } from "@/components/page-actions";
import { loadDocsIndex } from "@/lib/docs-index";
import { type Locale, splitLocale } from "@/lib/i18n";
import { appName } from "@/lib/shared";
import { docs } from "@/lib/source";

// ドキュメントはサイトのルート (BASE_PATH 直下) に置く。トップページは空の splat (index.mdx) になる
// 日本語のページはルート直下、英語のページは /en/ 配下 (先頭のセグメントで言語を判定する)
// /api/search.json・/llms.txt・/404 などの個別のルートは、TanStack Router のルートの順位付けによりこの splat より優先される
// 静的サイトとして配信するため、サーバー関数は使わない
// ローダーはサーバー (プリレンダー) とブラウザの両方で動く。ページの一覧はブラウザの source から読めないため、
// 索引 (api/docs.json) から引き、MDX の本文だけを fumadocs-mdx/macro のコレクションから読み込む
export const Route = createFileRoute("/_docs/$")({
    component: Page,
    loader: async ({ params }) => {
        const segments = params._splat?.split("/").filter((v) => v.length > 0) ?? [];
        const { locale, slugs } = splitLocale(segments);
        const index = await loadDocsIndex();
        const page = index.pages[locale][slugs.join("/")];
        if (!page) throw notFound();

        await docs.getPage(page.path)?.preload();
        return { locale, ...page };
    },
    head: ({ loaderData }) => ({
        meta: loaderData
            ? [
                  { title: `${loaderData.title} | ${appName}` },
                  ...(loaderData.description ? [{ name: "description", content: loaderData.description }] : []),
              ]
            : [],
    }),
});

function Content({ path, locale }: { path: string; locale: Locale }) {
    const page = docs.getPage(path);
    if (!page) throw new Error(`unknown page: ${path}`);

    const { toc } = use(page.load());
    const MDX = page.body;

    return (
        <DocsPage toc={toc} tableOfContent={{ style: "clerk" }}>
            <DocsTitle>{page.title}</DocsTitle>
            <DocsDescription>{page.description}</DocsDescription>
            <PageActions path={path} title={page.title ?? path} locale={locale} />
            <DocsBody>
                <MDX components={useMDXComponents()} />
            </DocsBody>
        </DocsPage>
    );
}

function Page() {
    const { locale, path } = Route.useLoaderData();

    return (
        <Suspense>
            <Content path={path} locale={locale} />
        </Suspense>
    );
}