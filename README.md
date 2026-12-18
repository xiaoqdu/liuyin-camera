<p align="center">
  <img src="docs/appicon.png" width="112" alt="留印相机图标"/>
</p>

<h1 align="center">留印相机</h1>

<p align="center">
  给每一张照片留下真实的时间与地点印记。<br/>
  一款用 Kotlin + Jetpack Compose 写的 Android 水印相机，<br/>
  面向考勤打卡、工程巡检、物资采购、材料验收、劳务用工等需要「现场留证」的场景。
</p>

<p align="center">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-100%25-7F52FF?logo=kotlin&logoColor=white"/>
  <img alt="Compose" src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white"/>
  <img alt="minSdk" src="https://img.shields.io/badge/minSdk-24%20(Android%207.0)-brightgreen"/>
  <img alt="targetSdk" src="https://img.shields.io/badge/targetSdk-36%20(Android%2016)-blue"/>
</p>

---

## 📱 界面预览

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/01-camera.png" width="210"/><br/><sub>相机取景</sub></td>
    <td align="center"><img src="docs/screenshots/02-preview.png" width="210"/><br/><sub>水印确认</sub></td>
    <td align="center"><img src="docs/screenshots/40-gallery.png" width="210"/><br/><sub>相册</sub></td>
    <td align="center"><img src="docs/screenshots/06-settings.png" width="210"/><br/><sub>设置</sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/85-emu-presets.png" width="210"/><br/><sub>行业模板</sub></td>
    <td align="center"><img src="docs/screenshots/87-emu-inspection-fields.png" width="210"/><br/><sub>巡检字段</sub></td>
    <td align="center"><img src="docs/screenshots/12-camera-map.png" width="210"/><br/><sub>地图水印</sub></td>
    <td align="center"><img src="docs/screenshots/39-export-card-border.jpg" width="210"/><br/><sub>成片导出</sub></td>
  </tr>
</table>

---

## ✨ 功能

### 拍摄

| 能力 | 说明 |
|---|---|
| 出片比例 | 3:4 / 9:16 / 1:1 / 全屏：**取景框即出片范围，所见即所得**；成片等比缩放完整放进目标比例，**不裁切**，多出的边用原图模糊铺底。全屏档取「当前屏幕可用区」的真实比例铺满，不写死 3:2 |
| 定时拍照 | 关闭 / 3s / 5s / 10s，全屏倒计时，倒计时中再按一次即取消 |
| 连拍 | 1 / 3 / 5 张，整批套用同一水印后逐张导出 |
| 闪光灯 | 关闭 / 常亮 / 自动，直接下发 `ImageCapture.flashMode` |
| 音量键快门 | 仅相机页消费，其它页面仍用于调音量 |
| 变焦 | 双指捏合，按镜头 `zoomState` 的可用范围限制，底部显示倍率 |
| 水平仪 | 旋转矢量（回退加速度计）算 roll，平放 ±1° 时中线变琥珀色 |
| 网格 | 三分构图辅助线，可开关 |

> 关于比例命名：竖屏手持时，「16:9」的取景范围本来就是竖构图的 9:16，业界惯用横向数字命名。为避免误解，界面上直接显示 **3:4 / 9:16 / 全屏**，内部存储值保持不变。

### 水印排版

- 两种排版：**大字时间**（今日水印式时间块）与**卡片水印**；设置预览、相机、确认页、Canvas 导出共用同一套绘制逻辑，所见即所得
- 4 种样式：纯色背景 / 圆角矩形 / 胶囊圆角 / 文字描边
- 4 种背景填充：纯色 / 无背景 / 圆角边框 / 渐变
- 5 个位置：左上 / 右上 / 左下 / 右下 / 居中，另支持拖拽微调（导出位置与预览一致）
- 5 种字体、7 种时间格式（含自定义 pattern）、字号滑块
- 文字颜色与边框颜色可调，自带取色器
- 可选显示经纬度；非空「标题」压在大字时间正上方
- 右下角品牌角标：`留印相机 / 相机 真实可验 / 防伪 XXXXXX`，右上角为当前坐标的地图缩略图

### 行业模板

除了基础、时间优先、简洁版三个通用模板，内置 7 套行业模板，每套都有**专属结构化字段**，不只是换文案：

| 模板 | 结构化字段 |
|---|---|
| 考勤打卡 | 姓名、工号、打卡类型（上班/下班）；启用后**自动锁定拍摄瞬间的时间与地点**，手动填写的位置一律不采信 |
| 工程巡检 | 巡检点位、设备运行、安全防护、环境卫生（勾选项）、隐患说明 |
| 物资采购 | 物资名称、规格型号、数量、单价 |
| 材料验收 | 材料名称、规格/批号、到场数量、验收结论 |
| 劳务用工 | 工种、出勤人数、人均工时、工时单价 |
| 微商水印 | 商品名称、价格、卖点/优惠 |
| 旅行记录 | 景点/地点、天气备注、同行 |

勾选项与选择项在成片里以「设备运行：正常 ✓」这类明细行呈现，字号小于主行、逐行落基线，不会被底板压住。

### 防伪码与验真

- 拍摄时间、经纬度、标题一起做 **HMAC-SHA256**，摘要经自定义字符表压成 **12 位**短码
- 字符表剔除了 `0/O/1/I` 等易混字符，方便人工抄写与电话核对
- 任一字段变化，码即完全不同；没有密钥无法反向伪造一条「码正确」的记录
- 验真页：输入 12 位码 → 在本机拍摄记录里反查 → 给出格式校验、记录命中、时间与地点比对结果
- 相册页顶部盾牌图标即验真入口

### 附加信息（逐项开关）

天气、温度、湿度、风速（open-meteo 免费接口，10 分钟缓存，失败静默降级）、农历、节日、星座、倒计时、海拔（GPS 或气压计）、方位角（罗盘/旋转矢量）、电量、网络状态、自定义备注行。

### 相册管理

- Room 建立导出照片索引，三列网格、按时间倒序
- 搜索框支持按标题 / 地点 / 防伪码检索
- 项目分类 chip 行、长按删除、全屏查看
- 空态提供「去拍照 / 从相册导入」两条引导

---

## 🏗️ 技术栈

| 层面 | 选型 |
|---|---|
| 语言 / UI | Kotlin + Jetpack Compose（Material 3），自绘图标与组件库 |
| 相机 | CameraX：`Preview` + `ImageCapture`，生命周期 `ON_START` 重绑，避免从预览页返回后会话失效 |
| 设置存储 | DataStore Preferences（全部水印参数 + 7 个拍摄参数） |
| 照片索引 | Room（`WatermarkPhoto` + `PhotoDao`） |
| 导航 | Navigation Compose |
| 定位 | Fused Location → 华为 HiLocation → LocationManager → 强制 GPS 四级回退 |
| 地图 | OpenStreetMap 栅格瓦片本地拼图 + 墨卡托投影，磁盘缓存，**无需任何地图 Key** |
| 天气 | open-meteo REST |
| 防伪 | HMAC-SHA256（`javax.crypto`） |
| 异步 | Coroutines + Flow |
| 构建 | AGP + KSP，`compileSdk 36 / minSdk 24 / JVM 11` |

---

## 📂 项目结构

```
app/src/main/java/com/example/watermark/
├── MainActivity.kt                 # 入口、底部导航、音量键转发
├── PhotoCache.kt                   # 拍摄缓存（连拍批次独立留存，退出时统一清理）
├── data/
│   ├── WatermarkSettings.kt        # 设置模型与全部枚举
│   ├── SettingsRepository.kt       # DataStore 读写
│   ├── WatermarkPhoto.kt           # 照片实体
│   ├── AppDatabase.kt              # Room 数据库
│   └── PhotoDao.kt                 # 照片 DAO
├── domain/
│   ├── WatermarkEngine.kt          # 水印绘制引擎（Canvas，导出与预览共用）
│   ├── AntiCounterfeit.kt          # 防伪码生成与校验
│   ├── IndustryLayout.kt           # 行业模板字段、编解码、版式强制
│   ├── ExtraFields.kt              # 天气/农历/海拔等附加字段拼装
│   ├── LocationProvider.kt         # 四级定位回退
│   └── MapThumbnail.kt             # 瓦片地图缩略图
├── ui/
│   ├── screens/
│   │   ├── camera/CameraScreen.kt              # 取景、工具条、水平仪、连拍
│   │   ├── watermark/WatermarkPreviewScreen.kt # 水印确认与导出
│   │   ├── gallery/PhotoGalleryScreen.kt       # 相册
│   │   ├── gallery/PhotoFullScreen.kt          # 全屏查看
│   │   ├── settings/SettingsScreen.kt          # 设置
│   │   └── verify/VerifyScreen.kt              # 验真
│   ├── components/                 # WmUIKit / WmIcons / ColorPicker / PermissionSheet
│   └── theme/                      # 深色琥珀主题
└── util/PermissionManager.kt       # 权限申请与说明
```

---

## 🛠️ 构建

环境要求：Android Studio（含 SDK 36）、JDK 11+。

```bash
git clone https://github.com/<your-name>/liuyin-camera.git
cd liuyin-camera

# Windows
gradlew.bat :app:assembleDebug

# macOS / Linux
./gradlew :app:assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。

安装到已连接设备：

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

配置：`applicationId = com.example.watermark`，`minSdk 24`，`targetSdk / compileSdk 36`。

---

## ⚠️ 已知限制

- **地图**：使用 OpenStreetMap 公共瓦片，大陆区域底图与常见 GCJ-02 坐标存在偏移，弱网下可能只显示空白占位；瓦片缓存保存在应用缓存目录。
- **防伪码**：目前是本地可复算的 HMAC 短码，不是服务端签发的码表，无法对外承诺「任何人可在线查真伪」。要做公开验真需要后端签发与码表。
- **数据库**：`AppDatabase` 版本 2 使用 `fallbackToDestructiveMigration`，升级会清空 App 内拍摄记录（系统相册里的成片不受影响）。上架前需换成正式 Migration。
- **尚未实现**：视频实时烧录水印、相册批量加水印（目前为单张导入 → 预览 → 导出）、水印模板收藏的 UI 入口。
- **平台**：仅竖屏、仅 Android；`com.example.watermark` 是示例包名，正式发布前需替换并签名。

---

## ☕ 支持

如果这个项目对你有帮助，欢迎请开发者喝杯咖啡。

<p align="center">
  <img src="docs/weixinpay.jpg" width="220" alt="微信收款码"/>
</p>

---

## 📄 许可

本项目仅供学习与参考使用，未附带开源许可证文件；如需商用或再分发，请先与作者联系。
