# 云晴天气 (YSWeather) — Wear OS 5 / 三星 Galaxy Watch7 独立天气应用

专为三星 Galaxy Watch7 国行（无 GMS）打造的原生独立 Wear OS 5 天气应用，采用 Wear Compose Material 3 视觉优先极简设计。

## 核心能力

- **零依赖独立运行**：不依赖 Google Play Services，直连免 Key Open-Meteo 气象与空气质量 API，支持原生 Android `LocationManager` + 国内 IP 定位兜底 + DataStore 离线缓存。
- **6 大精致页面（支持 Watch7 触控旋转表圈与线性马达微震）**：
  1. **实时天气**：随天气与昼夜/晚霞动态变化的天色与 60fps 粒子背景、超大字号温度、智能气象提醒胶囊。
  2. **24 小时预报**：三次贝塞尔平滑温度曲线 + 降水概率柱，旋转表圈逐小时查看。
  3. **7 日预报**：Apple 风格统一温标渐变条 + 弧形滚轮指示器。
  4. **日月天象**：纯本地天文算法（100% 离线可用），日出日落/月升月落双轨动画 + 3D 月相圆盘，旋转表圈可实时预览任意时刻天象。
  5. **专业指标 & 气压海拔**：晚霞/朝霞环形仪表盘、**手表硬件气压计结合 QNH 实时海平面气压反推海拔与 3 小时变天预警**、AQI、紫外线、湿度露点、能见度、风向罗盘。
  6. **城市与定位**：一键 GPS/IP 定位、手动刷新、已保存城市与国内热门城市快速切换。
- **三星表盘第三方组件（4 个独立 Complication）**：
  - `实时温度` / `晚霞概率` / `实时月相` / `气压海拔`
  - 全面声明 `SHORT_TEXT`、`LONG_TEXT`、`RANGED_VALUE`、`MONOCHROMATIC_IMAGE`，兼容三星 One UI 6 表盘所有小圆、弧形进度条、胶囊与长文本槽位。
- **Wear OS 负一屏磁贴（Tile）**：支持直接展示实时温度、高低温与晚霞概率，点击直达应用。
- **性能与体积压缩**：
  - 移除重型 Guava 依赖，改用轻量 `androidx.concurrent:concurrent-futures`；
  - 启用 R8 Full Mode、资源压缩、中英文语言裁剪、Release 日志剔除；
  - 纯矢量与 Canvas 绘制（零 PNG 位图）；
  - 非当前页自动暂停无限动画、后台 3 秒自动注销气压计传感器、模型全量 `@Immutable`。

## 在三星 Galaxy Watch7 上安装与配置表盘组件

1. 通过 GitHub Actions 下载 `YSWeather-release-apk`（或本地执行 `./gradlew assembleRelease`）。
2. 手表开启「开发者选项 → 无线调试」，使用 ADB 安装：
   ```bash
   adb connect <手表IP:端口>
   adb install -r app-release.apk
   ```
3. **添加三星表盘第三方组件**：长按 Watch7 表盘 → 点击「自定义」→ 左右滑到「复杂功能（组件）」→ 点击任意槽位 → 下滑找到 **「云晴天气」**，按需选择 **实时温度 / 晚霞概率 / 实时月相 / 气压海拔**。
