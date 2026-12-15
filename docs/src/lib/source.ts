import { llms, loader } from "fumadocs-core/source";
import { defineDocs } from "fumadocs-mdx/macro";

import { i18n } from "./i18n";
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

// llms.txt / llms-full.txt は既定の言語 (日本語) のページだけを載せる
export const docsLlms = llms(source, {
    renderUrl: (node) => toPublicUrl(node.url),
    renderPage: async (page) => `# ${page.data.title} (${toPublicUrl(page.url)})

${await page.data.getText("processed")}`,
});