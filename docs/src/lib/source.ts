import { llms, loader } from "fumadocs-core/source";
import { defineDocs } from "fumadocs-mdx/macro";

import { i18n, type Locale } from "./i18n";
import { docsRoute } from "./shared";

export const docs = defineDocs({
    dir: "content/docs",
    docs: {
        async: true,
        postprocess: {
            // llms-full.txt 用に処理済みの Markdown を残す
            includeProcessedMarkdown: true,
        },
    },
});

// *.mdx は日本語、*.en.mdx は英語のページになる (i18n の parser は既定の dot)
export const source = loader({
    source: docs.toFumadocsSource(),
    baseUrl: docsRoute,
    i18n,
});

// page.url は baseUrl (/) から始まり、Vite の base (BASE_PATH) を含まない
// llms.txt はルーターを通らないため、配置先のサブパスと末尾スラッシュをここで付ける
function toPublicUrl(url: string) {
    return `${import.meta.env.BASE_URL.replace(/\/+$/, "")}${url.replace(/\/+$/, "")}/`;
}

// llms.txt / llms-full.txt は言語ごとに書き出す (日本語は /llms*.txt、英語は /en/llms*.txt)
export const docsLlms = llms(source, {
    renderUrl: (node) => toPublicUrl(node.url),
    renderPage: async (page) => `# ${page.data.title} (${toPublicUrl(page.url)})

${await page.data.getText("processed")}`,
});

/** 指定した言語の llms.txt (index) または llms-full.txt (full) を返す */
export async function llmsResponse(kind: "index" | "full", locale: Locale): Promise<Response> {
    const body = kind === "index" ? await docsLlms.index(locale) : await docsLlms.full(locale);
    return new Response(body, { headers: { "Content-Type": "text/plain; charset=utf-8" } });
}