import { createFileRoute } from "@tanstack/react-router";

import { i18n } from "@/lib/i18n";
import { docsLlms } from "@/lib/source";

export const Route = createFileRoute("/llms-full.txt")({
    server: {
        handlers: {
            GET: async () =>
                new Response(await docsLlms.full(i18n.defaultLanguage), {
                    headers: { "Content-Type": "text/plain; charset=utf-8" },
                }),
        },
    },
});