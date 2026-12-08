# Canvas 课件触摸滑动修复

易童玩创音乐页面使用 Egret Canvas/eui.Scroller，仅响应拖动；原滚动模式只发鼠标滚轮。与 WebView 分支采用相同触摸手势逻辑，Gecko 通过 PanZoomController.onTouchEvent 传递原生触摸，保留原鼠标点击和悬停链路。切换模式、打开菜单、视图变化或失焦时取消手势。

从 main 672b048 在独立工作目录实现。保留 Gecko 依赖与 Android8+，构建脚本产物增加 gecko 标识，避免和轻量版混淆。新增通用原生 Canvas 滑动/取消/点击设备用例与本地夹具，测试依赖不进入应用 APK。操作时先将光标放入内容，再进入滚动模式；课件两侧空白不会滚动。

基线与修复后7个策略单元测试通过，Lint0错误7警告，assembleDebug/assembleDebugAndroidTest成功，APK v2签名验证通过。实施阶段未提交或推送。

原生触摸验收使用 PointerGestureTest：在应用内127.0.0.1临时端口提供调试 Canvas，网页收到 touchmove、touchcancel、click 后回传事件；不依赖辅助功能树读取 Canvas。运行 `./gradlew installDebug installDebugAndroidTest` 后执行 `adb shell am instrument -w -r -e class com.family.remotewave.PointerGestureTest com.family.remotewave.test/androidx.test.runner.AndroidJUnitRunner`。

本次模拟器在硬件和软件渲染下均无窗口焦点，测试停在 Activity.hasWindowFocus 前置断言，未完成 Gecko 触摸运行验收。不能声称实际网址或电视已实测成功；需用户用修复包复测。WebView 分支的同源修复已通过实际易童网址及触摸 Canvas、整页、内部区域和跨源 iframe 测试。

产物 `remotewave-gecko-0.1.0-20261208-1107.apk`：345,309,484字节（329.3128 MiB），SHA-256 `0fc8043ca1b21f3b1495e6b39b77e7764c051193dee0f140708f33a4752d66cc`。两版最终 APK 统一放在原项目 dist 目录供侧载比较。

用户已确认两个修复包测试无问题，并授权两个分支分别提交；具体设备与覆盖场景未提供，不据此扩大此前代理实测范围。未要求推送远端。
