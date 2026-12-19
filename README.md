# OpenHC · 哈弗 F7 2021 款有线 HiCar

本项目面向 **哈弗 F7 2021 款系列车机**。将 OpenHC 安装在车机上，用 USB 数据线连接支持 HiCar 的手机，即可在车机屏幕上使用手机导航、音乐和触控功能。本分支仅保留 USB 有线连接。

## 使用前准备

- **车机**需要运行 Android 6.0 或更高版本，允许安装 APK，支持 USB 主机模式和系统 VPN 授权。
- **手机**需要支持 HiCar。目前应用识别华为和荣耀手机。连接前请解锁手机并关闭「USB 调试」。
- **数据线和接口**都要支持数据传输。只能充电的线或 USB 口无法建立连接。

不同配置和固件的 USB 支持、音频路由、方向盘按键映射可能不同，尚未完成哈弗 F7 2021 款全系实车验证。请在停车时设置和测试。

## 首次连接

1. 在车机上安装包含有效连接参数的 APK，打开 OpenHC，点「开始有线连接」。
2. 按车机提示同意 VPN 授权。OpenHC 用它建立本应用专用的虚拟网卡，只处理与手机之间的 USB 网络通信。
3. 用数据线将手机接到车机的 USB 数据口，在车机上允许 OpenHC 访问 USB 设备。手机切换为 USB 网卡后，系统可能再次请求授权。
4. 在手机上点「连接」，按提示输入车机显示的 6 位连接码。配对成功后，后续插线可免码连接。

如需插线时自动打开应用，在「设置 → USB 连接」中开启「插线时不再弹窗」，并在系统提示时勾选「默认使用」。手机和 USB 网卡两种状态可能各需勾选一次。

## 常见问题

- **手机只充电或一直等待插线**。检查数据线、USB 数据口和手机的 USB 调试状态。拔线后至少等 5 秒再插入。
- **手机提示配对失败**。如果手机中仍有旧的车机配对记录，在手机的 HiCar 设置中删除对应记录，再重新插线配对。
- **提示缺少连接参数**。请按下方构建说明配置参数并重新打包。重复安装同一份 APK 无法补齐参数。

其他问题可在「设置 → 诊断 → 导出诊断日志」中保存日志。反馈时请附上车机固件版本、手机型号和系统版本、复现步骤及故障时间，并先检查日志中的隐私信息。详见[安全说明](SECURITY.md)。

## 构建

使用 JDK 17 和 Android SDK 36。连接实机需要自行准备有效的 `openhc-identity.json`。[示例文件](docs/identity.example.json)只展示格式，里面的占位值无法用于实际连接。

将参数文件单独放在仓库外的目录中，通过环境变量 `OPENHC_IDENTITY_DIR` 指定该目录，也可以在 `local.properties` 中设置 `openhc.identity.dir`。未配置时仍可编译和运行测试，应用会在首页提示缺少连接参数。

```sh
./gradlew check assembleDebug
```

调试包生成在 `app/build/outputs/apk/debug/`。USB 连接、配对和投屏流程见[架构说明](docs/ARCHITECTURE.md)。

## 许可与声明

本项目采用 [GPL-3.0-only](LICENSE) 许可。HiCar 是华为技术有限公司的商标。本项目为独立开源项目，与华为、长城汽车无隶属关系。

## Fork 来源与借鉴

本项目 Fork 自 [GGBondLab/OpenHC](https://github.com/GGBondLab/OpenHC)，在上游基础上精简为面向哈弗 F7 2021 款系列车机的 USB 有线版。感谢上游作者及贡献者。

1. [DiPlay](https://github.com/shihabal3amri/DiPlay) 为 OpenHC 提供了 Android 车机投屏接收端的设计参考。
2. [LinkeZhang/OpenHC](https://github.com/LinkeZhang/OpenHC) 的兼容性研究为鸿蒙 4.x 手机适配提供了参考。
3. 配对认证部分移植自 OpenHarmony 的 `security_device_auth`，采用 Apache-2.0 许可。来源、版本及其他依赖见[第三方声明](docs/THIRD_PARTY_NOTICES.md)。
