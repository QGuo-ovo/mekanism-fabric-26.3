ai project
ai项目 我自己和朋友玩的 不要相信它的质量 

# Mekanism 26.3 Fabric Port

Mekanism 核心、Generators 与 Tools 的非官方 Fabric 移植，面向 **Minecraft 26.3 / Java 25**。

> 本项目由 AI 全部维护，仍处于演进阶段。下载与安装前请阅读[已知限制](CHANGELOG.md#已知限制)。

## 下载

前往 [GitHub Releases](https://github.com/QGuo-ovo/mekanism-fabric-26.3/releases)：

- `mekanism-1.1.1.jar`：核心，**必装**。
- `mekanismgenerators-1.1.1.jar`：发电机与反应堆，按需安装。
- `mekanismtools-1.1.1.jar`：工具、武器与盔甲，按需安装。
- `SHA256SUMS.txt`：制品 SHA-256 校验清单。

同时安装 **Fabric API 0.167.0+26.3**。所有 Mekanism 模块必须使用同一版本，客户端与服务端安装相同的模块组合。

## 可选集成

JEI、EMI、Jade、WTHIT、CC: Tweaked 与 Trinkets Updated 均为可选集成，未安装时不会影响启动，也不会被打包进模组 jar。

## 构建

完整说明见 [`docs/BUILDING.md`](docs/BUILDING.md)。快速构建：

```bash
./gradlew build
cp build/libs/mekanism-1.1.1.jar mekanism_generators/libs/
cp build/libs/mekanism-1.1.1.jar mekanism_tools/libs/
(cd mekanism_generators && ./gradlew build)
(cd mekanism_tools && ./gradlew build)
```

## 文档

- [`docs/BUILDING.md`](docs/BUILDING.md)：构建、离线依赖与 CI/发布流程。
- [`docs/PORTING.md`](docs/PORTING.md)：移植结构、兼容层与已知限制。
- [`CHANGELOG.md`](CHANGELOG.md)：版本变更与发布说明。

## 许可与致谢

本项目基于 [joelyeen/mekanism_fabric](https://github.com/joelyeen/mekanism_fabric) 的早期移植工作继续维护；上游原模组为 [mekanism/Mekanism](https://github.com/mekanism/Mekanism)。相关代码保留 MIT 许可与第三方声明，见 `LICENSE`、`LICENSE.upstream` 与 `NOTICE.md`。
