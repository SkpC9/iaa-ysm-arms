# IAA 枪械使用 YSM 手臂

让 Iron's Artifice（IAA）的第一人称枪械手臂使用当前 YSM 模型的原生手臂网格和贴图，不再显示 IAA 自带的原版皮肤手臂。

- **当前版本：** `1.0.0`
- **下载：** [GitHub Releases](https://github.com/SkpC9/iaa-ysm-arms/releases/latest)
- **适用环境：** Minecraft `1.21.1`、NeoForge `21.1.x`
- **许可证：** [MIT](LICENSE)

> 本模组是非官方扩展，不包含 Iron's Artifice、Yes Steve Model 或 IAA×YSM 兼容模组的代码和素材。

> 开发说明：本项目的代码与文档在 AI 辅助下开发、整理和核对。

## 重要：自制依赖模组

本模组需要 `iaa_ysm_compat`（IAA x YSM Compat）。它是下面这个整合包的自制模组，**没有在公开模组站单独发布**，也不包含在本仓库或 Release 中：

**[整合包视频：https://www.bilibili.com/video/BV1h1ULzqEhM](https://www.bilibili.com/video/BV1h1ULzqEhM)**

请使用该整合包提供的 `iaa_ysm_compat`。只安装本模组和公开模组站上的其他 YSM 兼容模组，并不能替代它。

## 前置依赖

| 模组 | 要求 |
| --- | --- |
| Minecraft | `1.21.1` |
| NeoForge | `21.1.x` |
| Iron's Artifice（Iron的武备与巧械） | `1.21.1-1.2.0` 或更高 |
| IAA x YSM Compat（`iaa_ysm_compat`） | `1.0.2` 或更高，来自[上面的整合包](https://www.bilibili.com/video/BV1h1ULzqEhM) |
| Yes Steve Model（是，史蒂夫模型） | **必须为 `2.6.5-neoforge+mc1.21.1`** |
| GeckoLib | `4.9.6` 至 `4.9.x` |

Yes Steve Model 的版本是精确要求：本模组通过其内部实现读取骨骼、手臂网格和贴图，其他 YSM 版本可能无法加载或无法替换手臂。详见下面的[版本兼容边界](#版本兼容边界)。

## 安装

1. 准备 Minecraft `1.21.1`、NeoForge `21.1.x` 和上表中的全部前置模组。
2. 从 [Releases](https://github.com/SkpC9/iaa-ysm-arms/releases/tag/v1.0.0) 下载 `iaa_ysm_arms-1.0.0.jar`，放入游戏的 `mods` 目录。
3. 确认 `config/iaa_ysm_compat-client.toml` 中有：

   ```toml
   hideYsmFirstPersonHands = true
   ```

   这一项必须保持开启：原来的 IAA×YSM 兼容模组负责抑制 YSM 在相机空间叠加的那一套手臂，本模组则在 IAA 枪械的手臂骨骼里绘制模型手臂，两者不能互相替代。
4. 启动游戏，手持 IAA 枪械进入第一人称视角。

不需要额外安装数据包，也不需要为每个模型手动调整位置。

## 使用与配置

在游戏中依次打开：

```text
选项 / 暂停菜单 → 模组 → IAA x YSM: YSM Arm Geometry on IAA Guns → 配置
→ IAA 枪械使用 YSM 手臂
```

- **开启（默认）**：IAA 枪械使用当前 YSM 模型的第一人称手臂。
- **关闭**：立即恢复 IAA 自带手臂。
- 修改下一帧生效，不需要重开世界或重启游戏。
- 对应配置项为 `useYsmArms`，保存在 `config/iaa_ysm_arms-client.toml`。

手臂位置由当前 YSM 模型的真实手端几何自动计算，不提供需要针对模型反复调整的横向或纵向滑块。除这个开关外无需其他设置。

## 支持的功能

- 第一人称下，用当前 YSM 模型的左右手臂网格替换 IAA 原版皮肤手臂。
- 自动跟随 IAA 枪械的手臂动画，包括持枪、瞄准、开火后坐、换弹等骨骼动作。
- 自动适配不同臂长、手宽、手端偏移以及带袖口/装饰的自定义 YSM 模型。
- 同时支持可读取 `arm.json` 的模型包，以及加密/二进制的 `.ysm` 模型。
- 仅替换第一人称手臂。枪身、配件、枪口焰、枪械动画以及第三人称表现仍走原有流程，第三人称持枪动作由 `iaa_ysm_compat` 提供。

## 常见问题

### 进入游戏后手臂没有替换

按顺序检查：

1. Yes Steve Model 是否为 `2.6.5-neoforge+mc1.21.1`；
2. `iaa_ysm_compat` 是否来自所链接的整合包且已启用；
3. `config/iaa_ysm_compat-client.toml` 中 `hideYsmFirstPersonHands` 是否为 `true`；
4. 模组配置里的“IAA 枪械使用 YSM 手臂”是否开启；
5. 当前是否为第一人称并手持 IAA 枪械。

若上述均正常但日志中仍有 `[IAA-YSM-Arms]` 警告，请附上日志和 YSM 版本反馈。

### 启动时报缺少依赖

确认安装了上表列出的所有模组。若只是缺少 `iaa_ysm_compat`，请从[整合包](https://www.bilibili.com/video/BV1h1ULzqEhM)获取该自制模组；它没有独立的公开下载。

### 更新 YSM 后不能使用

见下面的[版本兼容边界](#版本兼容边界)。当前版本只支持 YSM `2.6.5-neoforge+mc1.21.1`。

### 如何卸载

删除 `mods/iaa_ysm_arms-1.0.0.jar` 即可；也可以在配置界面关闭开关临时恢复 IAA 原手臂。两种方式都不会改动模型文件或其他模组。

---

以下内容面向维护者和想了解实现的人，普通用户完成上面的安装即可。

## 版本兼容边界

当前 JAR 的依赖声明：

| 组件 | 声明的版本范围 |
| --- | --- |
| NeoForge | `[21.1.0,21.2.0)` |
| Minecraft | `[1.21.1,1.21.2)` |
| Iron's Artifice | `[1.21.1-1.2.0,)` |
| IAA×YSM 兼容模组 | `[1.0.2,)` |
| Yes Steve Model | `[2.6.5-neoforge+mc1.21.1]` |
| GeckoLib | `[4.9.6,5.0.0)` |

**YSM 精确锁定在 `2.6.5-neoforge+mc1.21.1`。** 本项目通过反射访问该版本 YSM 的内部类、方法和字段以取得配置、模型数据、骨骼、贴图并调用原生手臂渲染器。这些名称经过混淆，不是 YSM 对外承诺的 API；新版 YSM 即使功能看起来没变，名称和描述符也可能改变。若需要支持新版 YSM，必须核对新版 JAR 的映射并适配代码。

其他保护措施：

- **IAA 结构探测**：`IaaArmMixinPlugin` 在应用 Mixin 前读取 `GunInHandRenderer.class` 字节码，确认目标方法签名和 `FirstPersonArmsModel.forSkin(...)` 调用仍在。不匹配就跳过注入，保留 IAA 原手臂。注入本身标记为 `require = 0`。
- **YSM 运行时探测**：反射解析失败时停用替换并只记录一次警告，不会把异常抛进游戏主循环。
- **渲染异常回退**：绘制阶段出错时返回 `false`，IAA 继续绘制它自己的手臂。

## 实现概览

### 渲染接入

- 原 IAA×YSM 兼容模组继续负责抑制 YSM 独立的相机空间 `RenderHandEvent` / `RenderArmEvent` 手臂。
- Mixin 注入 `GunInHandRenderer.handleFirstPersonHandRendering(...)` 中 `FirstPersonArmsModel.forSkin(...)` 的调用位置；该位置已经检查过第一人称、本地玩家、左右手臂骨骼和双手占用条件。
- 对 `left_arm` / `right_arm`，使用 YSM 自己的原生渲染器分别以 mask `1` / `2` 绘制 YSM 手臂网格和贴图，然后取消 IAA 在该骨骼的皮肤手臂绘制。
- 渲染使用与 IAA 枪械及原手臂相同的 `RenderType.entityCutoutNoCull`，使光影包对枪和手臂采用同一实体光照管线。
- 手臂网格不再额外镜像或旋转，只平移到测量得到的中心；这样三角形绕序、顶点法线和左右手性保持正确。

### 不同模型的手臂定位

不同作者的模型在手臂长度、手端宽度、pivot 和旋转上差异很大，因此不使用模型 ID 白名单，也不直接相信骨骼 pivot 的中点。`YsmArmBridge.centersFor(...)` 依次尝试：

1. **读取 `arm.json`（首选）**
   - 支持 `config/yes_steve_model/builtin` 内置目录、`custom` 目录和可读取的 custom ZIP；同时支持带 `ysm.json` 的新结构，以及只有 `arm.json` 的旧式/精简结构。
   - 模型 ID 会规范化 `.zip` / `.ysm` 后缀，并匹配包内根目录名、ZIP 文件名或显示名。
   - 通过 `parent` 链判断左右手臂，只保留名称以 `Left` / `Right` 开头的核心手臂链，排除挂在手臂下但不属于核心链的装饰骨骼。
   - YSM 的手端在低 Y、肩部在高 Y。只取最低 Y 端 2 像素范围内的核心方块作为手端带，用其几何中心定位，避免中段袖口和装饰把横向中心拉偏。
   - Y 取完整核心手臂的中心并映射到 IAA 的局部 `y=0.375`；左右手 X 分别映射到固定的 `-0.125`（左）和 `-0.03125`（右）。位置与手宽无关。
   - YSM 载入模型时已把 arm.json 的 X 轴镜像到原生空间，所以读取的中心也做相同 X 转换。原生顶点测量和 pivot 兜底本来就在原生空间中，不再转换。
   - 如果核心骨骼或其父骨骼带有旋转，静态方块包围盒不能代表实际姿态，会改用下面的实际顶点测量。
2. **原生顶点测量**
   - 用于无法读取 `arm.json` 的 `.ysm` 模型、带旋转的核心手臂，以及上述模型定位失败的情况。
   - 用 YSM 原生渲染器临时把该侧手臂画到一个只记录顶点坐标的 `BoundsVertexConsumer`，取实际输出网格低 Y 手端带的中心和宽度范围；不会保存整臂顶点。
   - 为了让面剔除不受玩家世界坐标影响，先将当前 ModelView 的逆矩阵作为测量根姿态，再把输出顶点通过原 ModelView 变换回模型空间。
3. **骨骼 pivot 链兜底**
   - 读取 `LeftArm` / `RightArm`，匹配 `HandLocator`（含编号变体）、`ForeArm`、`Hand`，以根与末端的 pivot 中点估算。
   - 处理单侧缺 locator、根位于错误半轴等情况，并保留镜像对称回退。
4. 若仍无可用数据，则不绘制 YSM 手臂，由 IAA 原手臂显示。

### 性能

- 每个模型的手臂中心只在首次使用时计算一次，缓存在以 YSM arm model 对象为键的弱引用表中。
- 缓存命中时不会扫描模型目录/ZIP，也不会遍历骨骼或读取骨骼字段。
- `.ysm` 模型标识会直接跳过不可用的 `arm.json` 扫描，进入原生顶点测量。
- 顶点采样只在首次测量期间存在；之后只保留少量中心数值。
- 渲染只在 IAA 真正渲染第一人称手臂骨骼时触发，空手或非第一人称没有额外测量。

## 项目文件

- [`iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/ArmConfig.java`](iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/ArmConfig.java)：客户端配置定义。
- [`iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/IaaYsmArms.java`](iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/IaaYsmArms.java)：注册配置与配置界面。
- [`iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/ArmPlacement.java`](iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/ArmPlacement.java)：局部中心到 IAA 骨骼空间的平移换算，以及 pivot 估算。
- [`iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/YsmModelGeometry.java`](iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/YsmModelGeometry.java)：读取 `arm.json`，计算手端核心网格中心。
- [`iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/YsmArmBridge.java`](iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/YsmArmBridge.java)：YSM 数据读取、缓存、配置开关与原生渲染器接入。
- [`iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/YsmArmRenderer.java`](iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/YsmArmRenderer.java)：在 IAA 手臂骨骼空间内绘制。
- [`iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/mixin/GunInHandRendererMixin.java`](iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/mixin/GunInHandRendererMixin.java)：IAA 注入点。
- [`iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/mixin/IaaArmMixinPlugin.java`](iaa-ysm-arms/src/main/java/com/dsh/iaaysmarms/mixin/IaaArmMixinPlugin.java)：IAA 结构探测。
- [`iaa-ysm-arms/scripts/build.ps1`](iaa-ysm-arms/scripts/build.ps1) / [`verify.ps1`](iaa-ysm-arms/scripts/verify.ps1)：构建与静态契约核验。
- [`iaa-ysm-arms/src/main/resources/assets/iaa_ysm_arms/lang/zh_cn.json`](iaa-ysm-arms/src/main/resources/assets/iaa_ysm_arms/lang/zh_cn.json) / [`en_us.json`](iaa-ysm-arms/src/main/resources/assets/iaa_ysm_arms/lang/en_us.json)：配置界面文本。
- [`LICENSE`](LICENSE) / [`iaa-ysm-arms/LICENSE`](iaa-ysm-arms/LICENSE)：MIT 许可。

## 从源码构建

需要 JDK 21、PowerShell，以及本地安装好的 Minecraft 1.21.1 NeoForge 开发环境依赖、IAA、GeckoLib 和对应的 NeoForge 库文件。

```powershell
.\iaa-ysm-arms\scripts\build.ps1 `
  -MinecraftHome '<你的 .minecraft 目录>' `
  -PackRoot '<包含 mods 的版本目录>' `
  -JavaHome '<JDK 21 目录>'

.\iaa-ysm-arms\scripts\verify.ps1 `
  -PackRoot '<包含 mods 的版本目录>' `
  -MinecraftHome '<你的 .minecraft 目录>' `
  -JavaHome '<JDK 21 目录>'
```

也可以用环境变量 `MINECRAFT_HOME`、`PACK_ROOT`、`JAVA_HOME` 提供这三个路径。`verify.ps1` 只做静态检查：JAR 条目、IAA 注入签名、YSM 原生调用签名、版本范围、配置注册、语言键以及与已安装 JAR 的哈希一致性。

构建产物输出到 `iaa-ysm-arms/dist/iaa_ysm_arms-1.0.0.jar`。
