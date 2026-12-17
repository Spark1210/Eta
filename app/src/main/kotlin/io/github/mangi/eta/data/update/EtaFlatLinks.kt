package io.github.mangi.eta.data.update

/**
 * 合并版（Spark1210/Eta）仓库与更新链接集中配置。
 * 原 Eta Flat 作者的网盘/交流群/反馈表单分发已移除，更新走 fork 仓 update.json + GitHub Releases。
 */
internal object EtaFlatLinks {
    const val REPO_URL = "https://github.com/Spark1210/Eta"
    const val ISSUES_URL = "https://github.com/Spark1210/Eta/issues"
    const val LATEST_RELEASE_API_URL = "https://api.github.com/repos/Spark1210/Eta/releases/latest"
    const val LATEST_RELEASE_WEB_URL = "https://github.com/Spark1210/Eta/releases/latest"
    const val UPSTREAM_REPO_URL = "https://github.com/Mangi-11/Eta"

    const val FEEDBACK_FORM_URL = ISSUES_URL

    const val QQ_GROUP_NAME = ""
    const val QQ_GROUP_NUMBER = ""
    const val QQ_GROUP_JOIN_URL = ""

    const val DEFAULT_QUARK_URL = ""
    const val DEFAULT_QUARK_PASSCODE = ""

    const val DEFAULT_BAIDU_URL = ""
    const val DEFAULT_BAIDU_PASSCODE = ""

    const val UPDATE_MANIFEST_BRANCH = "merge/flat-4.5.0"
    const val UPDATE_MANIFEST_RAW_URL =
        "https://raw.githubusercontent.com/Spark1210/Eta/$UPDATE_MANIFEST_BRANCH/update.json"
    const val CHANGELOG_WEB_URL =
        "https://github.com/Spark1210/Eta/blob/$UPDATE_MANIFEST_BRANCH/CHANGELOG.md"
    const val KNOWN_ISSUES_RAW_URL =
        "https://raw.githubusercontent.com/Spark1210/Eta/$UPDATE_MANIFEST_BRANCH/docs/known-issues.md"

    val UPDATE_MANIFEST_URLS: List<String> = listOf(UPDATE_MANIFEST_RAW_URL)

    val KNOWN_ISSUES_URLS: List<String> = listOf(KNOWN_ISSUES_RAW_URL)
}
