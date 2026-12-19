package com.xinghe.livetv.data

/**
 * 「实时翻译」支持的识别语言（电视节目所用的语言），译文固定为简体中文。
 *
 * @property bcp47 传给系统语音识别（SpeechRecognizer）的语言标签
 * @property bingCode 传给必应翻译的源语言代码
 * @property label 界面展示名称
 */
enum class TranslateLanguage(val bcp47: String, val bingCode: String, val label: String) {
    EN("en-US", "en", "英语"),
    ZH("zh-CN", "zh-Hans", "中文"),
    JA("ja-JP", "ja", "日语"),
    KO("ko-KR", "ko", "韩语"),
    AR("ar-SA", "ar", "阿拉伯语"),
    DE("de-DE", "de", "德语"),
    FR("fr-FR", "fr", "法语"),
    ES("es-ES", "es", "西班牙语"),
    RU("ru-RU", "ru", "俄语");

    companion object {
        val DEFAULT: TranslateLanguage = EN

        fun fromBcp47(code: String?): TranslateLanguage =
            entries.firstOrNull { it.bcp47 == code } ?: DEFAULT
    }
}