# uf-op

一个 LSPosed 模块，给 ColorOS 补两个系统界面上的小改动：**去掉流体云胶囊两侧的圆弧**，以及**在状态栏显示实时功耗文字**。附带一个位置微调面板：时间、通知图标、电池、信号和功耗文字都能各自拖到想要的位置，改完立刻生效。

![位置微调](docs/position-card.png)

这两条弧在系统里是「胶囊指示器」，本来只在胶囊收成一个圆点的时候才该出现。但实际用下来它有两种藏不住的状态：收成圆点时一直在，展开成一整条宽卡片（歌词、媒体、热点）时也照样画在卡片两端。如果你同时装了 Color lyric 这类把歌词塞进流体云的模块，卡片会经常保持展开态，那两条弧就几乎一直挂在前摄左右，很碍眼。

本模块把这两个视图的绘制直接跳过：位置、布局、卡片本身都不动，只是不画那两条弧。

![原理示意](docs/before-after.png)

## 效果

一个开关，管两种状态：

- **收起成圆点**：两条弧不画
- **展开成宽卡片**：两条弧不画——包括搭配 **Color lyric**（terramoor）把歌词显示进流体云的那种展开态
- **关掉开关**：上面两种状态全部交还系统原生绘制，等于没装

切换即时生效，不需要重启系统界面。

![真机实测：两种状态 × 开关开/关](docs/verify-both-states.png)

上面四张是同一台机器连续截的（realme PYB110，ColorOS 17，汽水音乐 + Color lyric 歌词胶囊）：关掉开关，圆点两侧和展开卡片两侧的弧都回到原位；打开开关，两种状态一起消失。

## 界面（1.22.0 重做）

设置页照 LSPosed 管理器重做：底部三个页签，其余内容按页归位。

- **概览**：模块总开关 + 运行状态。状态判定靠心跳——App 发一条 `com.ufop.CFG` 广播，SystemUI 里的钩子收到后把时间戳写进 `Settings.Global`（`ufop_hb_time` / `ufop_hb_ver`），App 读回来就能分辨「运行正常 / 响应变慢 / 未注入」，同时显示作用域、模块版本和已启用功能数
- **功能**：原先那一整套开关都在这里——隐藏胶囊弧线、实时功耗、电池温度、超级岛小圆点、超阈值变红、位置微调
- **关于**：GitHub 项目入口，以及从 LSPosed 管理器搬过来的「主题与语言」「备份与恢复」两个子页
  - 主题：跟随系统 / 浅色 / 深色，改完立刻重建界面
  - 语言：跟随系统 / 简体中文 / English，全部文案就地双语，不依赖系统语言
  - 备份与恢复：把全部 `ufop_*` 设置项导出成一份 JSON（SAF 选路径），导入时原样写回并广播刷新

桌面图标换成了自适应图标（前景是 QQ 头像，`mipmap-anydpi-v26/ic_launcher.xml`），旧的 `mipmap-xxxhdpi/ic_launcher.png` 作为低版本兜底。

## 状态栏实时功耗（1.16.0 新增）

把 O Next Box 的「状态栏功耗指示」搬了过来，并改成位置可以自己拖。

- **显示内容**：放电为负、充电为正，一位小数，例如 `-1.3 W`；打开「显示电池温度」后变成 `-1.3 W 37.8℃`
- **出现位置**：插入到状态栏时钟右边那个占位槽（`clock_for_fake`）的后面，所以默认就贴着时钟
- **刷新**：亮屏 1.2 秒一次，最近 3 次采样取平均压抖动；息屏降到 5 秒一次
- **颜色/字号**：颜色每次从时钟 TextView 现取，明暗主题自动跟随；字号 11sp 加粗

### 位置怎么调

App 里有「状态栏」分组 →「位置微调」卡片：先点一个元素（时间 / 通知图标 / 电池 / 信号 / 功率 / 温度 / 小圆点），再用卡片里那条「上下」和那条「左右」滑杆调它。拖动时状态栏里的东西立刻跟着动，靠的是 `Settings.Global` 写入 + 一条 `com.ufop.CFG` 广播直接把 SystemUI 叫醒重画，不用重启系统界面。

七个元素各存各的偏移、互不牵连：功率和温度是两个独立的 `TextView`，四个状态栏原生元素是直接对 `clock_for_fake`、`notification_icon_area`、`battery`、`statusIcons` 这几个 view 设 `translationX/Y`（1.19 起）。温度基准是「时钟右缘 + 固定 50dp」，不按功率视图宽度算，否则调功率时温度会跟着走（1.18 之前的 bug）。

功率/温度文字的横坐标基准按**未平移的布局坐标**算，所以挪「时间」不会把功耗文字一起带走。

原生元素贴着父容器边缘摆的时候，父容器默认会裁掉超出部分——所以往右挪一点就整块消失（看起来像被透明遮罩挡住）。1.19.4 起把这几条 view 的**整条祖先链**都设成 `clipChildren=false`、`clipToPadding=false`、`clipToOutline=false`（记录原值，卸载时还原），在窗口范围内就能随便挪。真正挪出屏幕边缘的部分还是会被窗口本身裁掉，这是物理边界。

1.17.0 起文字不再插进时钟后面那个 `LinearLayout`，而是挂到状态栏根布局（`FrameLayout`）上靠 `translationX` 定位——那个槽位在 App 内只有很窄一段，挤在里面会被压到胶囊底下甚至换行。

- 横向 `-260 … +300dp`，可以从时钟位置一路拖到屏幕两边
- 纵向 `-16 … +10dp`，只能小范围微调

纵向上限是结构性的：文字是插在状态栏那个窗口里的，`translationY` 一旦越过窗口下边界就会被窗口本身裁掉（不是父布局的 `clipChildren`，那层已经关掉了）。实测 `dy=+16dp` 只剩半截、`+40dp` 完全消失。想真正拖到状态栏以外，得改成在 SystemUI 里另开一个悬浮窗口，这一版没做。

### 超阈值变红（1.20.0 新增）

功率、温度各有一道阈值，任一数字越过自己的阈值就单独变红（`0xFFFF3B30`），另一个仍是跟时钟走的系统字色；滑到最左（关闭）即恢复跟随系统字色。

- 功率比的是**绝对值**：放电是负数，`-5.0 W` 按 `5.0 W` 算，否则放电永远不超标
- 温度直接比数值
- 范围：功率 `0～20.0 W`、温度 `0～80.0 ℃`，步进 0.1，0 表示关闭
- 阈值判定在后台线程算完随文本一起投递给主线程；阈值状态变化本身也算「变了」，不会因为数字没变被「未变不重绘」这条优化拖到十几秒后才变色

### 跟原生图标一起淡出（1.20.2 新增）

这两段文字是挂在状态栏根布局上的，不属于「状态栏内容」那一坨容器，所以上滑停顿呼出多任务栏时，系统把时钟、电池、信号整体淡掉，文字却留在原地，观感很割裂。

做法：给根布局挂一个 `OnPreDrawListener`，每帧画之前读一次参照图标（优先电池、其次信号、最后时钟）的实际透明度——`getAlpha()` 不会从父布局继承，所以要把祖先链的 alpha 一路乘上来，参照图标本身被 `setVisibility` 藏了就归零——有变化才写回我们的两个视图。整段只做了几次 `getAlpha()` 和比较，没变化不写，不会引入额外的 invalidate。

时钟不能当参照：锁屏上它本来就是藏起来的。

### 小米超级岛小圆点（1.21.0 新增）

流体云胶囊右侧补一个纯黑实心圆，直径取胶囊高度的 0.8 倍、垂直居中、间距 5dp，凑成 HyperOS 那种「一长一圆」的双岛观感。

- 锚点是插件里的 `capsule_view`（`CapsuleView`），不是铺满整条状态栏的 `seedling_card_container`——拿后者当锚点会把圆点甩到屏幕外（1440×160 的外壳）
- 胶囊每次展开/收起宽度都会变，所以位置也在 `OnPreDrawListener` 里逐帧对位，只在坐标变化超过半像素时才写
- 没有流体云时（`capsule_view` 宽高为 0 或不可见）圆点自动隐藏；跟状态栏原生图标共用同一套 alpha，多任务栏呼出时一起淡掉
- 位置独立：`ufop_pos_dot_x` / `_y`，在「位置微调 → 小圆点」里用两条滑杆调，和另外六个元素互不牵连
- 只画形状，不接管第二路任务：OS々 的「右侧圆胶囊」是能单独绑定任务、独立展开卡片的，那部分要 hook OPPO 的胶囊插件内部逻辑，本模块没做

### 数据从哪来

优先 `BatteryManager.BATTERY_PROPERTY_CURRENT_NOW`，拿不到再退回 `/sys/class/power_supply/battery/current_now`。

单位有个坑：官方文档说这个属性是 µA，但本机（realme PYB110 / ColorOS 17）返回的其实是 mA（1566 就是 1.566 A）。所以代码里做了量级判定——先按 µA 算，结果小于 0.05 W 就按 mA 再算一遍，超过 60 W 再退回 µA。这样两种机型都不会算出 `0.0 W` 或者 `6000 W`。

顺带一提，本机 sysfs 的 `current_now` 和框架值一致，但 `dumpsys battery` 里的 `Battery current` 是另一套统计（283 mA vs 1566 mA），别拿它对照。用 `Charge counter` 两分钟差值验算过，实际在 1 A 上下，和框架值对得上。

### 和 O Next Box 共存

两套同时开会看到两个功耗文字。已经用 root 把 O Next Box 的 `statusbar_power_enabled` 改成 `false`（原值备份在 `_work/onext.xml`，改回 `true` 再按原属主/chmod/restorecon 写回即可恢复）。

### 配置键（`Settings.Global`）

| 键 | 含义 |
| --- | --- |
| `ufop_power_on` | 实时功耗开关 |
| `ufop_power_temp` | 是否显示温度 |
| `ufop_power_dx` / `ufop_power_dy` | 功率的偏移，单位 dp×10 的整数 |
| `ufop_temp_dx` / `ufop_temp_dy` | 温度的偏移，单位同上 |
| `ufop_pos_clock_x` / `_y` | 时间的偏移（同一个 id 可能有多份，全部一起平移） |
| `ufop_pos_notif_x` / `_y` | 通知图标区的偏移 |
| `ufop_pos_battery_x` / `_y` | 电池（含百分比）的偏移 |
| `ufop_pos_signal_x` / `_y` | 信号/WiFi 图标的偏移 |
| `ufop_power_thr` | 功率报警阈值，W×10 的整数，0 = 关闭 |
| `ufop_temp_thr` | 温度报警阈值，℃×10 的整数，0 = 关闭 |
| `ufop_dot_on` | 超级岛小圆点开关 |
| `ufop_pos_dot_x` / `_y` | 小圆点相对胶囊右缘的偏移，单位同上 |
| `ufop_hide_ears` | 隐藏弧线（旧功能） |

SystemUI 侧读 `Settings.Global` 不需要权限，App 侧写入需要 `WRITE_SECURE_SETTINGS`（已 grant）。原来的 ContentProvider 通道被 ColorOS 的 `OplusAppStartupManager` 拦了（`prevent start com.ufop ... by contentprovider com.android.systemui`），只留作兜底。

## 适用环境

- ColorOS 17（Android 15/16），实测机型 realme PYB110 / RMX5200
- 需要 LSPosed，作用域勾选 **系统界面（com.android.systemui）**
- 其他 ROM 没有这套胶囊实现，装了也没用
- 和 Color lyric 之类的流体云联动模块可以共存，互不冲突

## 原理

那两条弧不是 SystemUI 的主 APK 画的。定位过程：

1. 弧线资源在 `SystemUI.apk` 里是 `res/drawable/oplus_capsule_indicator_left.xml`（`0x7f08144e`）和 `..._right.xml`（`0x7f08144f`）
2. 但 `CapsuleEarView.onDraw` 的调用计数恒为 0，`MetaBallEarManager` 的状态方法也不参与——说明真正画弧的不是它们
3. 给 `View.draw(Canvas)` 挂上探针，按坐标筛出真正在画的视图：

   ```
   android.widget.ImageView 16x134  id=0x7f090106  parent=CapsuleContainer   # 左
   android.widget.ImageView 16x134  id=0x7f090152  parent=CapsuleContainer   # 右
   ```

   它们来自 `SystemUIPlugin.apk` 的 `com.oplus.systemui.plugins.seedling.capsule.ui.view.CapsuleContainer`，
   每个 ImageView 里装的就是上面那两个 VectorDrawable。

4. 关键点：**同一个 ImageView 在圆点态和展开态都会被绘制**，所以只要在这一层拦，两种状态一次解决。
   展开态由 Color lyric 之类的外部模块驱动时也一样，因为弧不是它们画的，是 SystemUIPlugin 画的。

5. 模块 hook `View.draw(Canvas)`，命中这两个 id 且父容器属于 `plugins.seedling.capsule` 时直接 `setResult(null)`：

   ```java
   if (v.getId() == 0x7f090106 || v.getId() == 0x7f090152) {
       p.setResult(null);   // 不画，但不改布局
   }
   ```

## 开关是怎么生效的（这里有个大坑）

模块跑在 `com.android.systemui` 进程里，拿 Context 有讲究：

- 用 `ActivityThread.currentActivityThread().getSystemContext()` 拿到的是**包名为 `android`** 的 Context。
  拿它去查 SettingsProvider 会直接抛：

  ```
  SecurityException: Given caller package android is not running in process ...
  ```

  结果就是开关怎么拨都读不到，永远落回默认值——表现成「关了也不恢复」。

- 正确做法是 hook `Application.attach(Context)`，拿到的才是 SystemUI 自己的 Context（包名 `com.android.systemui`）。

开关值走三条通道，可靠性从高到低：

1. 广播 `com.ufop.CFG`：App 拨开关时直接推给系统界面，立即生效
2. ContentProvider `content://com.ufop.cfg/hide`：跨进程读取
3. `Settings.Global` 的 `ufop_hide_ears`：兜底

## 构建

不需要 Gradle，只用 SDK 自带工具（javac → d8 → aapt2 → zipalign → apksigner）。
脚本需要 **PowerShell 7（pwsh）**，Windows 自带的 5.1 请改用 `pwsh` 运行：

```powershell
pwsh -File .\build.ps1                       # 自动探测 SDK 位置
pwsh -File .\build.ps1 -Sdk "D:\Android\Sdk" # 或手动指定
```

SDK 探测顺序：`-Sdk` 参数 → `ANDROID_HOME` → `ANDROID_SDK_ROOT` → 常见安装路径；
platform 与 build-tools 都取已安装的最高版本。

产物：`uf-op.apk`。

## 安装

```bash
adb install -r uf-op.apk
adb shell pm grant com.ufop android.permission.WRITE_SECURE_SETTINGS   # 需要 root 或 shell 权限
```

1. 在 LSPosed 里启用「uf-op」，作用域勾 **系统界面**
2. 重启系统界面（或重启手机）让它加载
3. 打开 App，开关默认已开

## 装了没反应？先看这里

LSPosed 是按 `assets/xposed_init` 里的类名去加载入口的。这个文件如果和 `AndroidManifest.xml` 的 `package` 对不上（比如改了包名却漏改它），类加载失败，LSPosed 不会弹任何提示，模块就是「启用状态但完全没注入」，表现是开关怎么拨都没变化。

排查顺序：

1. `adb shell su -c 'grep -a ufop /data/adb/lspd/log/modules_*.log'`，能看到 `ufop 1.15.2 loaded` 才算真的注入成功
2. 看不到就先核对 `app/src/main/assets/xposed_init` 是否等于 `<包名>.MainHook`
3. 重装模块后 LSPosed 有时要刷新一次：打开一次 LSPosed 管理器，再重启系统界面

## OTA 之后如果失效

系统 OTA 可能改掉资源 id。重新确认的方法：临时把 `MainHook` 里的 id 判断换成打印所有 `ImageView` 的绘制（`v.getClass()`、`v.getId()`、`getLocationOnScreen`、父类名），跑一次就能看到新的 id，改常量重新构建即可。

## License

MIT