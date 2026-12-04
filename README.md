# 岛实验室 / IslandLab

一个 LSPosed 模块，用于**去掉 ColorOS 流体云（灵动胶囊）前摄两侧那两条圆弧短线**。

按 ColorOS 原本的设计，这两条弧只在胶囊收起成圆点时出现；一旦胶囊展开显示歌词、媒体、热点等宽卡片，它们仍然会被画在卡片两端，很碍眼。本模块把这两个视图的绘制直接跳过：位置、布局、卡片本身都不动，只是不画那两条弧。

![原理示意](docs/before-after.png)

## 效果

- 开关打开（默认）：收起成圆点、展开显示歌词/媒体/热点，两侧都没有弧
- 开关关掉：完全恢复系统原生绘制

切换即时生效，不需要重启系统界面。

## 适用环境

- ColorOS 17（Android 15/16），实测机型 realme PYB110 / RMX5200
- 需要 LSPosed，作用域勾选 **系统界面（com.android.systemui）**
- 其他 ROM 没有这套胶囊实现，装了也没用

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

4. 模块 hook `View.draw(Canvas)`，命中这两个 id 且父容器属于 `plugins.seedling.capsule` 时直接 `setResult(null)`：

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

  结果就是开关怎么拨都读不到，永远落回默认值——表现成“关了也不恢复”。

- 正确做法是 hook `Application.attach(Context)`，拿到的才是 SystemUI 自己的 Context（包名 `com.android.systemui`）。

开关值走三条通道，可靠性从高到低：

1. 广播 `com.islandlab.CFG`：App 拨开关时直接推给系统界面，立即生效
2. ContentProvider `content://com.islandlab.cfg/hide`：跨进程读取
3. `Settings.Global` 的 `islandlab_hide_ears`：兜底

## 构建

不需要 Gradle，只用 SDK 自带工具（javac → d8 → aapt2 → zipalign → apksigner）。
脚本需要 **PowerShell 7（pwsh）**，Windows 自带的 5.1 请改用 `pwsh` 运行：

```powershell
pwsh -File .\build.ps1                       # 自动探测 SDK 位置
pwsh -File .\build.ps1 -Sdk "D:\Android\Sdk" # 或手动指定
```

SDK 探测顺序：`-Sdk` 参数 → `ANDROID_HOME` → `ANDROID_SDK_ROOT` → 常见安装路径；
platform 与 build-tools 都取已安装的最高版本。

产物：`IslandLab.apk`。

## 安装

```bash
adb install -r IslandLab.apk
```

1. 在 LSPosed 里启用「岛实验室」，作用域勾 **系统界面**
2. 重启系统界面（或重启手机）让它加载
3. 打开 App，开关默认已开

## OTA 之后如果失效

系统 OTA 可能改掉资源 id。重新确认的方法：临时把 `MainHook` 里的 id 判断换成打印所有 `ImageView` 的绘制（`v.getClass()`、`v.getId()`、`getLocationOnScreen`、父类名），跑一次就能看到新的 id，改常量重新构建即可。

## License

MIT