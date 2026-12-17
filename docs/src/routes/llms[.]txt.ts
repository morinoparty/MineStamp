import { createFileRoute } from "@tanstack/react-router";

import { i18n } from "@/lib/i18n";
import { llmsResponse } from "@/lib/source";

// 既定の言語 (日本語) のページの一覧
export const Route = createFileRoute("/llms.txt")({
    server: {
        handlers: {
            GET: () => llmsResponse("index", i18n.defaultLanguage),
        },
    },
});