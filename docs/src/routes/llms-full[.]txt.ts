import { createFileRoute } from "@tanstack/react-router";

import { i18n } from "@/lib/i18n";
import { llmsResponse } from "@/lib/source";

// 既定の言語 (日本語) のページの全文
export const Route = createFileRoute("/llms-full.txt")({
    server: {
        handlers: {
            GET: () => llmsResponse("full", i18n.defaultLanguage),
        },
    },
});