import { createFileRoute } from "@tanstack/react-router";

import { llmsResponse } from "@/lib/source";

// 英語のページの全文
export const Route = createFileRoute("/en/llms-full.txt")({
    server: {
        handlers: {
            GET: () => llmsResponse("full", "en"),
        },
    },
});