import { createRootRoute, HeadContent, Outlet, Scripts, useLocation } from "@tanstack/react-router";
import { RootProvider } from "fumadocs-ui/provider/tanstack";

import SearchDialog from "@/components/search";
import { localeOfPath } from "@/lib/i18n";
import { i18nUI } from "@/lib/translations";

import appCss from "@/styles/app.css?url";
import tokensCss from "@/styles/tokens.css?url";

export const Route = createRootRoute({
    head: () => ({
        meta: [
            { charSet: "utf-8" },
            { name: "viewport", content: "width=device-width, initial-scale=1" },
            { title: "MineStamp Documentation" },
            {
                name: "description",
                content: "Minecraft サーバー向けスタンプ/絵文字チケットプラグイン MineStamp のドキュメント",
            },
        ],
        links: [
            // ファビコン (public/)。BASE_PATH 配下のプレビューでも解決できるよう、URL には base を付ける
            { rel: "icon", href: `${import.meta.env.BASE_URL}favicon.ico`, sizes: "32x32" },
            { rel: "apple-touch-icon", href: `${import.meta.env.BASE_URL}apple-touch-icon.png` },
            // Tailwind のレイヤー順を先に確定させるため、app.css を tokens.css より前に読み込む
            { rel: "stylesheet", href: appCss },
            { rel: "stylesheet", href: tokensCss },
            // Satoshi (欧文) と源柔ゴシック (和文)
            { rel: "stylesheet", href: "https://api.fontshare.com/v2/css?f[]=satoshi@1&display=swap" },
            {
                rel: "stylesheet",
                href: "https://shogo82148.github.io/genjyuugothic-subsets/GenJyuuGothicL-P-Medium/GenJyuuGothicL-P-Medium.css",
            },
            {
                rel: "stylesheet",
                href: "https://shogo82148.github.io/genjyuugothic-subsets/GenJyuuGothicL-P-Bold/GenJyuuGothicL-P-Bold.css",
            },
        ],
    }),
    component: RootComponent,
});

function RootComponent() {
    // 表示中のページの言語 (/en/ 配下なら英語、それ以外は日本語)
    const locale = localeOfPath(useLocation({ select: (location) => location.pathname }));

    return (
        <html lang={locale} suppressHydrationWarning>
            <head>
                <HeadContent />
            </head>
            <body className="flex flex-col min-h-screen">
                {/* ダークモードは提供しないため、テーマ (next-themes 相当) を無効にしてライト固定にする */}
                {/* 言語の一覧と表示中の言語を渡すと、サイドバーに言語の切り替えが表示される */}
                <RootProvider search={{ SearchDialog }} theme={{ enabled: false }} i18n={i18nUI.provider(locale)}>
                    <Outlet />
                </RootProvider>
                <Scripts />
            </body>
        </html>
    );
}