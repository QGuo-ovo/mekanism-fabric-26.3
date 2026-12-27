# Mekanism Tools (Fabric Port)

Mekanism: Tools 的非官方 Fabric 移植，提供 Paxel、剑、矛、盾牌，以及青铜、青金石、锇、精炼荧石、精炼黑曜石与钢材质的工具和盔甲。

- Minecraft 26.3 / Java 25 / Fabric Loader 0.20.1+ / Fabric API 0.167.0+26.3
- Gradle 9.8.2 / Fabric Loom 1.19.7
- 模组 id：`mekanismtools`
- 依赖：核心 `mekanism >=1.1.0`

## 构建

在仓库根目录先构建核心，再把 plain jar 复制到本模块：

```bash
./gradlew build
cp build/libs/mekanism-1.1.0.jar mekanism_tools/libs/
(cd mekanism_tools && ./gradlew build)
```

产物为 `mekanism_tools/build/libs/mekanismtools-1.1.0.jar`。请勿复制 `-sources.jar`。

## 运行时

将 `mekanism-1.1.0.jar`、`mekanismtools-1.1.0.jar` 与 Fabric API 放入 `mods/`。JEI 插件为可选集成，运行时需要 JEI 与 MezzConfig；未安装宿主模组时本模块仍可正常启动。

## 目录

- `ported/java/`：从上游生成并提交的 Java 源码。
- `src/main/java/`：Fabric 入口、注册与客户端胶水代码。
- `src/main/resources/`：模组元数据、Access Widener、Mixin、模型、贴图、配方、标签与语言文件。
- `tools/`：源码/资源再生成工具。

## 许可

MIT。上游版权与许可声明见 `LICENSE`、`../LICENSE.upstream` 与 `NOTICE.md`。
