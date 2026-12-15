import { experimental_useSearch as useSearch } from "fumadocs-core/search/client";
import {
    SearchDialog,
    SearchDialogClose,
    SearchDialogContent,
    SearchDialogHeader,
    SearchDialogIcon,
    SearchDialogInput,
    SearchDialogList,
    SearchDialogOverlay,
    type SharedProps,
} from "fumadocs-ui/components/dialog/search";
import { useI18n } from "fumadocs-ui/contexts/i18n";

import { i18n, type Locale } from "@/lib/i18n";
import { searchDocs, toKeywords } from "@/lib/search";

// 静的サイトとして配信するため、ビルド時に書き出した検索インデックスをブラウザで読み込んで検索する
export default function DefaultSearchDialog(props: SharedProps) {
    // 表示中のページの言語のインデックスを検索する
    const locale = (useI18n().locale ?? i18n.defaultLanguage) as Locale;
    const search = useSearch((query) => searchDocs(query, locale));
    // 一致箇所の強調は空白区切りの語ごとに行われるため、助詞を除いた検索語を渡す
    const data = search.data && { ...search.data, query: toKeywords(search.data.query) };

    return (
        <SearchDialog {...search} data={data} {...props}>
            <SearchDialogOverlay />
            <SearchDialogContent>
                <SearchDialogHeader>
                    <SearchDialogIcon />
                    <SearchDialogInput />
                    <SearchDialogClose />
                </SearchDialogHeader>
                <SearchDialogList />
            </SearchDialogContent>
        </SearchDialog>
    );
}