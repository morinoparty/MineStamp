import { createFileRoute } from "@tanstack/react-router";

import { llmsResponse } from "@/lib/source";

// 英語のページの一覧
export const Route = createFileRoute("/en/llms.txt")({
    server: {
        handlers: {
            GET: () => llmsResponse("index", "en"),
        },
    },
});