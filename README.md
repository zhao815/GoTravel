# 去旅行 GoTravel

> 📦 安装包下载：[Releases](https://github.com/zhao815/GoTravel/releases/latest)（装好可直接用，没配高德 Key 也能跑，地图页会提示）

模仿十六番旅行、**无广告**的旅行 App：地图优先 + 点位挂帖子 + 用户自己组行程一键排顺路。原生 Kotlin 安卓实现（AGP 9.5.3 / Kotlin 2.2.10 / Gradle 9.9.3 / compileSdk 34 / minSdk 29）。

## 功能（v1）

| 页 | 要点 |
|---|---|
| 地图页 | 全屏高德地图 + 分类筛选 chips（景点/美食/公园/住宿/避雷，多选）+ 缩放聚合气泡 + 点位卡 bottom sheet + 行程 FAB 徽标 |
| 点位详情页 | 封面头部 + 信息区五项 + 一键导航（高德）+ 帖子流倒序（原地展开评论区、二级回复）+ 附近同类 3 卡 + 双 FAB |
| 行程编辑页 | 起点三来源（当前位置/行程内点位/手动搜）+ 长按拖动排序 + 删除可撤销 + 实时计数 + 吸底「帮我排顺路」 |
| 路线结果页 | 整条动线画线 + 序号徽标 + 按住宿点自动分段 + 三态时长提示 + 每段导航（高德）+ 拖动重排（多开提示 + 恢复推荐） |

核心算法：开放式 TSP（起点固定、纯里程最短），≤8 全排列暴力 / 9~11 暴力+剪枝 / 12~20 最近邻+2-opt / 20+ 2-opt+局部修正；距离走高德路径规划（矩阵本地缓存 24 小时），时间只做提示绝不重排。

## 构建

```bash
./gradlew assembleDebug        # 调试包 → app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest    # JVM 单元测试（TSP 金标准算例）
```

- 用 Android Studio 打开本目录即可；`local.properties`（`sdk.dir`）由 IDE 自动生成，或手填 SDK 路径。
- 需要 JDK 17 及以上（Android Studio 自带 JBR 即可）。
- 依赖从 Google Maven / Maven Central 拉取；国内网络建议给 Gradle 配代理（`gradle.properties` 里的 `systemProp.https.proxyHost`）。

## 高德地图 Key（自己配，不进仓库）

仓库里**没有任何真实 Key**，`AndroidManifest.xml` 写的是占位符 `${AMAP_KEY}`，构建时由 `app/build.gradle.kts` 从 `local.properties` 注入。没配 Key 时 App 照常可用：地图页显示「地图未启用」，距离矩阵自动降级成直线距离。

配置步骤：

**方式一：装在手机里直接填（推荐给普通用户）**

装好 APK 后打开 App，点首页右上角 **⚙**（或“地图未启用”卡片上的“填写 Key ›”），把 32 位 Key 粘进去，点“保存并启用”，App 会重新加载地图。填错了随时回来改或点“清除已填的 Key”。

不需要改源码、不需要重新编译——高德地图 SDK（`MapsInitializer.setApiKey`）和搜索 SDK（`ServiceSettings.setApiKey`）都支持运行时设置 Key。

> 注意：别人用你发布的 APK 时，他申请的 Key 必须绑定 **包名 `com.gotravel.app` + 你这个 APK 的签名 SHA1**。所以你发布时应该在 README / Release 说明里公布“包名 + 签名 SHA1”，别人申请时照着填。SHA1 用 `keytool -list -v -keystore 你的.jks -alias 你的别名` 查。

**方式二：构建期注入（开发者自己用）**

1. 到高德开放平台（lbs.amap.com）注册开发者并实名认证，控制台「应用管理 → 创建新应用 → 添加 Key」，服务平台选 **Android 平台**。
2. 填 **Package name**：`com.gotravel.app`；填 **SHA1**：本机签名证书的指纹。
   - Debug 包：`keytool -list -v -keystore %USERPROFILE%\.android\debug.keystore -alias androiddebugkey -storepass android -keypass android`
   - 或在工程里跑 `.\gradlew.bat signingReport`
3. 在工程根目录 `amap.properties` 里填（这个文件已被 `.gitignore` 忽略；同目录有 `amap.properties.example` 模板）：

   ```
   AMAP_KEY=你申请到的32位key
   ```

   也可以不改文件，用环境变量：`$env:AMAP_KEY="..."` 再构建。
4. 重新构建安装即可。想确认是否生效：地图页顶部不再出现「地图未启用」。

新克隆仓库的人要做什么：复制 `amap.properties.example` 为 `amap.properties`（或复制 `local.properties.example` 为 `local.properties` 配 SDK 路径），填自己的 `AMAP_KEY`——用自己的包名+SHA1 申请自己的 Key。

### 关于泄露（重点）

- **客户端 Key 一定能被反编译看到**，APK 里藏不住，任何安卓 App 都一样。所以安全靠的是高德侧的**包名 + SHA1 绑定**：别人拿到你的 Key，包名或签名对不上就调不通。
- 真正要小心的两种情况：
  - **Debug Key**。所有人本机的 `debug.keystore` 是同一个，SHA1 相同。如果你把「绑定 debug SHA1」的 Key 提交上去，别人把包名改成 `com.gotravel.app`、用默认 debug 签名，就能直接用你的额度。所以 debug Key 也不要提交。
  - **Release Key 泄露的后果**主要是额度被别人蹭（免费配额），不是功能被抄。
- 万一真泄露：去高德控制台把那个 Key 删掉重建，绑定不变，重新填进 `local.properties` 即可，代码零改动。
- 本仓库已忽略 `local.properties`、`*.jks`、`*.keystore`、`keystore.properties`，提交前可以 `git status` 复核一遍。

## 依赖与联网白名单（AC-21）

| 依赖 | 用途 | 协议 |
|---|---|---|
| androidx (core/appcompat/activity/recyclerview/room) | 基础库 + 四表 Room | Apache-2.0 |
| com.google.android.material 1.11.0 | Material 3 组件 | Apache-2.0 |
| kotlinx-coroutines-android 1.7.3 | 异步 | Apache-2.0 |
| com.github.bumptech.glide 4.16.0 | 帖图加载 | BSD-2 |
| com.amap.api:3dmap 9.8.3 | 地图渲染 | 高德 SDK 协议 |
| com.amap.api:search 9.7.1 | 路径规划算真实距离 / 输入提示 | 高德 SDK 协议 |

除高德 SDK 与（v2 接入后的）Supabase 内容接口、图片域名外**无任何外联**；无统计/埋点 SDK、无广告 SDK。

## 深浅色（AC-20）

`values/colors.xml`（浅）与 `values-night/colors.xml`（深）两套同名 token，主题 `Theme.Material3.DayNight` 跟随系统；布局与代码只引用 token，高德底图随 uiMode 切 day/night。

## 权限（能少则少）

- `INTERNET`：高德地图 SDK；
- `ACCESS_COARSE_LOCATION`：仅「当前位置」起点（AC-02，拒绝后起点选择器降级）。

## 帖子后端

`PostRepository` 接口层 + 本地 Room 实现（游客模式）；Supabase 凭据到位后新增实现即可，界面零改动。

## 数据

- 种子数据（`SeedData.kt`）：深圳等 9 城的精选点位（含金标准算例六点）+ 13 帖 + 7 评论（坐标 gcj02），首次启动写入 Room。
- 开放景区数据：可批量导入全国 15 万条景点（`latestOnly` 按城市查询，不会全量进内存），导入在后台进行，完成后列表自动刷新。
- 无 Key 时仍可用：地图显示「地图未启用」，距离矩阵自动降级为直线估算，路线页顶部有明确提示。

## 许可

GPL-3.0（见 `LICENSE`）。
