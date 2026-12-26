# 轻地铁 (Subway Lite) — Android 原生版

包名（Application ID）：`com.subwaylite.au`  
技术栈：Kotlin + Jetpack Compose + Material 3 + 原生只读 SQLite（48 城离线数据）

## 如何通过 GitHub 云端直接编译 APK（适配 Muse 浏览器）

1. 在 GitHub 新建一个仓库（例如 `Subway-Lite-Android`）。
2. 将本压缩包解压后的全部文件上传/推送到仓库根目录（包含 `.github/workflows/build-android.yml`）。
3. 推送完成后，打开仓库顶部的 **Actions** 页面，等待 **Build Android APK** 工作流自动运行完成（约 3–5 分钟，使用免费 `ubuntu-latest`）。
4. 点进该次构建记录，在底部 **Artifacts** 区域下载 `SubwayLite-Android-debug-apk`，解压后即可获得 `.apk` 文件安装到安卓手机。

## 已内置与适配的能力
- **48 城真实离线数据库**（`app/src/main/assets/subway_lite.db`，仅 2.84 MB）：含 48 城 360 条线、6,679 座车站、15,795 条首末班时刻表。
- **无卡顿原生换乘**：独立局部输入状态 + 80ms 防抖 + SQLite 索引联想 + 离线 Dijkstra 多策略换乘算法。
- **双模地图**：四路 CDN 按需下载 48 城线网 SVG 并本地缓存 + OpenStreetMap 车站地理地图（替代 Apple MapKit）。
- **Android 原生生态替代**：常驻通知栏实时行程进度（替代灵动岛）、桌面小组件（替代 WidgetKit）、App Shortcuts（替代 Siri 快捷指令）、Material 3 + 折叠屏/大屏自适应侧栏、GitHub Releases 更新检查、一键跳转系统应用权限页。
- **工具箱**：GPS 实时测速、BYOK AI 助手（DeepSeek / OpenAI / Claude / Kimi / 通义千问等）、在建进度、轨道视野简报、全国 48 城规模排行、本地出行备忘录。
