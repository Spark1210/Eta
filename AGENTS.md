# Eta 合并版（Spark1210/Eta）开发规范

本仓库是 Mangi-11/Eta 的 fork，分期合并衍生版功能：Eta Flat（已合入）、Next、Eta AI、Nexo。
基底为原版 main，依赖以原版为准（Kotlin 2.5.0、Miuix rc06）；DB 以原版版本为基、迁移须幂等对账两条升级路径（原版数据与 Flat coexist 数据）。
更新分发走本仓库 update.json + GitHub Releases，不带衍生版作者的网盘/交流群/捐赠入口。
敏感文件红线：keystore.properties、*.jks、local.properties 已 gitignore，严禁强制添加或把密钥写进源码/日志。
