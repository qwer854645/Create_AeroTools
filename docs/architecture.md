# 代码职责与兼容边界

本轮是以轴为核心的第一阶段重构，不是全项目重写。重构不改变注册名、物品/方块 ID、端口 NBT 键、配置路径、默认参数或物理计算公式。已经验证的气动手感应通过游戏回归继续确认，编译通过不代表物理等价已实测。

## 轴物理

- `block/DriveShaftPhysics`：稳定门面。选择物理实现，转发同步、销毁、维度清理、全局清理与 actor 更新。链接管理和方块实体只访问这一入口。
- `block/ArticulatedShaftPhysics`：普通轴与新气动模型的运行对象、单关节生命周期、actor 唯一更新者选择、角摩擦、中心弹簧及末端协调。不再以“DirectPneumatic”命名混淆普通轴。
- `block/LegacyShaftPhysics`：仅旧气动模型的实体杆兼容后端，保留盒体、双关节和重建流程。不得在内部调用或选择新后端。
- `block/ShaftBodyAccess`：物理接口边界，统一结构所有者判断、局部锚点、锚点速度、逆有效质量、世界冲量转局部冲量及诊断能量计算。不得在此修改链接或配置。
- `block/ShaftForceSettings`：将兼容的服务器配置解析成普通/气动受力参数；不持有关节、不操纵世界。
- `block/ShaftDiagnostics`：指定端口诊断节流与日志，以及开发启动的轴向隔离开关；保留既有日志字段，不能修改控制目标或物理状态。
- `util/PneumaticSpring`、`PneumaticEndStop`、`PneumaticMotor`、`PneumaticControl`、`ShaftOverload`、`DriveTravel`：可单测的纯数值规则。

调用路径：方块实体的 `sable$physicsTick` → 门面 → 中心弹簧后端；全局物理步 → 门面 → 新后端清理 + 旧后端更新。不要在两条路径中重复驱动新轴。

## 链接与方块实体

`DriveLinkTracker` 仍负责 UUID 索引、互相链接、迁移/卸载宽限、掉落和拉断规则。`DrivePortBlockEntity` 负责持久化及 Create 动能传播；`PneumaticPortBlockEntity` 负责红石、滚轮目标与显示。它们不直接访问后端的运行 Map。

`ShaftSelection` 保存物品第一次点选，保留 FirstPort 键且不删除用户其他 NBT；`ShaftPicking` 提供可单测的射线拾取；`ShaftLinkRules` 只验证连接规则；`ShaftRecovery` 只发还物品及确定掉落位置。`DriveLinkTracker` 保留必须共同维护的注销、孤儿宽限、收纳挂起和逻辑断链顺序，避免将一个事务拆成跨类可变状态。

## 收纳及工具枪

`StructureGroups` 负责组收集、整组恢复和回滚协调；`CapsuleReferences` 负责 UUID 映射；`CapsuleStorage` 负责物品上的待移除/待回滚状态。工具枪仍由 `PhysicsToolGun` 与客户端、网络载荷协作。本轮没有改写其状态机或存档格式。

## 验证

运行 `compileJava processResources test`，不运行 `build`、`jar`、`jarJar`。物理回归使用测试副本，覆盖黄铜回弹、安山自由滑动、气动目标及末端负载、甩动恢复、卸载重载、组装拆解及轴回收。配置分类见 `configuration.md`，游戏检查见 `regression-checks.md`。
