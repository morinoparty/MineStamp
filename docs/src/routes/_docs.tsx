import { createFileRoute, Outlet, useLocation } from "@tanstack/react-router";
import { useFumadocsLoader } from "fumadocs-core/source/client";
import { DocsLayout } from "fumadocs-ui/layouts/docs";

import { loadDocsIndex } from "@/lib/docs-index";
import { localeOfPath } from "@/lib/i18n";
import { baseOptions } from "@/lib/layout.shared";

// ドキュメントのページに共通するレイアウト (パスを持たないルート)
// ページツリーはすべてのページで同じなので、索引 (api/docs.json) から全言語分を一度だけ読み、ページ遷移では読み直さない
export const Route = createFileRoute("/_docs")({
    component: Layout,
    loader: async () => (await loadDocsIndex()).trees,
    staleTime: Infinity,
});

function Layout() {
    const trees = useFumadocsLoader(Route.useLoaderData());
    // 言語はパス (/en/...) から決める。言語を切り替えてもローダーは読み直さず、表示するツリーだけを変える
    const locale = localeOfPath(useLocation({ select: (location) => location.pathname }));

    return (
        <DocsLayout {...baseOptions(locale)} tree={trees[locale]}>
            <Outlet />
        </DocsLayout>
    );
}