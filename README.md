# 去旅行 GoTravel

地图优先、无广告的旅行 App：标注地点、看图看帖子、把想去的地方一键排成顺路行程。

> 安装包：[Releases](https://github.com/zhao815/GoTravel/releases/latest)

## 功能

- **地图**：分类筛选（景点 / 美食 / 住宿 / 避雷）、缩放聚合、地点列表、切换城市
- **地点详情**：封面与信息、一键导航、帖子、附近同类
- **行程**：选起点、拖动排序、删除可撤销、一键排顺路
- **路线**：按住宿点分段求最顺路、七种出行方式、拖动重排、逐站打卡

## 构建

```bash
./gradlew assembleDebug      # 出包
./gradlew testDebugUnitTest  # 单元测试
```

Android Studio 打开即可。JDK 17+，compileSdk 34，minSdk 29。

## 高德 Key

仓库里没有 Key。装好后在 App 内填：首页右上角 ⚙ → 粘贴自己的 32 位 Key → 保存。不填也能用，地图显示未启用，距离按直线估算。

申请 Key：高德开放平台，平台选 Android，Package name 填 `com.gotravel.app`，SHA1 用自己的签名证书。

开发者也可以在根目录建 `amap.properties`（`AMAP_KEY=...`）在构建时注入，该文件不入库。

## 许可

GPL-3.0，见 `LICENSE`。
