# uf-op

一个 LSPosed 模块，用于**去掉 ColorOS 流体云（灵动胶囊）前摄两侧那两条圆弧短线**。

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