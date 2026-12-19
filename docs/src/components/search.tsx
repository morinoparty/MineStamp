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
import { useDocsSearch } from "@/lib/search";

// 静的サイトとして配信するため、ビルド時に書き出した検索インデックスをブラウザで読み込んで検索する
export default function DefaultSearchDialog(props: SharedProps) {
    // 表示中のページの言語のインデックスを検索する
    const locale = (useI18n().locale ?? i18n.defaultLanguage) as Locale;
    const search = useDocsSearch(locale);

    return (
        <SearchDialog {...search} {...props}>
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