# MineStamp Documentation

[Fumadocs](https://fumadocs.dev) と [TanStack Start](https://tanstack.com/start)、[Vite+](https://viteplus.dev) (`vp`) で作った静的なドキュメントサイトです。色は [Panda CSS](https://panda-css.com) で生成した chlorophyll のデザイントークンを使います。日本語 (`ja`, デフォルト) と英語 (`en`) のバイリンガル構成です。

公開ドメイン: `minestamp.plugin.morino.party` (GitHub Pages のカスタムドメイン設定で管理)

## URL

ドキュメントはサイトのルートに置きます。

- 日本語: `/`、`/player/`、`/admin/` …
- 英語: `/en/`、`/en/player/`、`/en/admin/` …
- `llms.txt` / `llms-full.txt`: 日本語のページの一覧と全文
- `api/search.json`: 検索インデックス (言語ごとに検索します)

## 開発

```bash
pnpm install
pnpm dev
```

`http://localhost:3000` で確認できます。

## チェック

```bash
pnpm run check      # vp check --fix (Oxlint / Oxfmt)
pnpm run typecheck  # tsc --noEmit
```

## ビルド

```bash
pnpm build
```

すべてのページをプリレンダーし、静的サイトを `out/` に出力します (`404.html`、`llms.txt`、`llms-full.txt`、`api/search.json` を含みます)。

PR プレビューなどサブパス配信の場合は `BASE_PATH` 環境変数を指定してビルドします。

```bash
BASE_PATH=/minestamp/abc1234/docs pnpm build
```

## コンテンツ

- `content/docs/**` … MDX ドキュメント本体
  - `*.mdx` … 日本語 (デフォルト)
  - `*.en.mdx` … 英語
  - `meta.json` / `meta.en.json` … サイドバーの並び・カテゴリ
- ` ```mermaid ` のコードブロックは Mermaid の図として描画されます。
