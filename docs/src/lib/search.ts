import type { SearchClient } from "fumadocs-core/search/client";
import { staticClient } from "fumadocs-core/search/client/orama-static";

import type { Locale } from "./i18n";
import { searchIndexUrl } from "./shared";

// 検索語としては意味を持たず、ほぼすべての文に一致してしまう助詞
const particles = new Set(["の", "を", "に", "は", "が", "で", "と", "も", "へ", "や"]);

// インデックスは URL ごとにキャッシュされるため、条件の違うクライアントを並べても読み込みは 1 回で済む
// 上から順に試し、最初に見つかった結果を使う
function createClients(locale: Locale): SearchClient[] {
    return [
        // すべての語を含むもの
        staticClient({ from: searchIndexUrl, locale, search: { threshold: 0 } }),
        // いずれかの語を含むもの (「ページを追加したい」のような文での検索)
        staticClient({ from: searchIndexUrl, locale }),
        // 1 文字違いまで許すもの (basepath → BASE_PATH)。短い日本語の語では無関係な語にも一致するため、最後に試す
        staticClient({ from: searchIndexUrl, locale, search: { threshold: 0, tolerance: 1 } }),
    ];
}

// 言語ごとのクライアント (表示中のページの言語のインデックスだけを検索する)
const clientsByLocale = new Map<Locale, SearchClient[]>();

function getClients(locale: Locale): SearchClient[] {
    let clients = clientsByLocale.get(locale);
    if (!clients) {
        clients = createClients(locale);
        clientsByLocale.set(locale, clients);
    }
    return clients;
}

/**
 * 検索語から助詞を取り除き、空白区切りにする (スタンプの追加 → スタンプ 追加)
 *
 * 助詞だけの検索語や、Intl.Segmenter のないブラウザでは、入力をそのまま返す
 */
export function toKeywords(query: string): string {
    if (typeof Intl.Segmenter !== "function") return query;

    const segments = new Intl.Segmenter("ja", { granularity: "word" }).segment(query);
    const keywords = Array.from(segments, ({ segment }) => (particles.has(segment) ? " " : segment))
        .join("")
        .trim();
    return keywords || query;
}

/** 表示中の言語のページを厳しい条件から順に検索し、最初に見つかった結果を返す */
export async function searchDocs(query: string, locale: Locale) {
    const keywords = toKeywords(query);
    for (const client of getClients(locale)) {
        const results = await client.search(keywords);
        if (results.length > 0) return results;
    }
    return [];
}