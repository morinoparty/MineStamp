import { type Locale, localeHome } from "./i18n";

export const appName = "MineStamp";
// ドキュメントはサイトのルートに置く (トップページがドキュメントの index になる)
export const docsRoute = "/";

export const gitConfig = {
    user: "morinoparty",
    repo: "MineStamp",
    branch: "master",
};

// Modrinth のプロジェクトページ。undefined にするとリンクを表示しない
export const modrinthUrl: string | undefined = "https://modrinth.com/plugin/MineStamp";

// BASE_URL は Vite の base (例: /minestamp/<sha>/docs/、GitHub Pages のカスタムドメインなら /)。静的ファイルの URL には base を付ける
export const searchIndexUrl = `${import.meta.env.BASE_URL}api/search.json`;
export const docsIndexUrl = `${import.meta.env.BASE_URL}api/docs.json`;

// ドキュメントの全文 (src/routes/llms-full[.]txt.ts、英語は src/routes/en/llms-full[.]txt.ts)。
// 言語ごとに分け、既定の言語は /llms-full.txt、それ以外は /<言語>/llms-full.txt に置く。base は fumadocs-ui のボタンが付けるため含めない
export function llmsFullPath(locale: Locale): string {
    return `${localeHome(locale)}llms-full.txt`;
}