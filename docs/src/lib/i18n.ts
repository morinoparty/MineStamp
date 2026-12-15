import { defineI18n } from "fumadocs-core/i18n";

// 日本語 (*.mdx) を既定、英語 (*.en.mdx) を /en/ 配下に置く
// 既定の言語は URL に言語を付けない (/player/ と /en/player/)
export const i18n = defineI18n({
    defaultLanguage: "ja",
    languages: ["ja", "en"],
    hideLocale: "default-locale",
});

export type Locale = (typeof i18n.languages)[number];

/**
 * ルートからの相対パス (base を除いたもの) の先頭から言語を取り出す
 *
 * 先頭が既定以外の言語なら、その言語と残りのスラッグを返す。それ以外は既定の言語のページとして扱う
 */
export function splitLocale(segments: string[]): { locale: Locale; slugs: string[] } {
    const [first, ...rest] = segments;
    const locale = i18n.languages.find((lang) => lang !== i18n.defaultLanguage && lang === first);
    if (locale) return { locale, slugs: rest };
    return { locale: i18n.defaultLanguage, slugs: segments };
}

/** ルートからのパス (例: /en/player/) の言語 */
export function localeOfPath(pathname: string): Locale {
    return splitLocale(pathname.split("/").filter((v) => v.length > 0)).locale;
}

/** 言語のトップページのパス (base を含まない) */
export function localeHome(locale: Locale): string {
    return locale === i18n.defaultLanguage ? "/" : `/${locale}/`;
}