# Sable 2.0.7 适配

目标：Minecraft 1.21.1 / NeoForge 21.1.228 / Sable 2.0.7。

上游发布：https://github.com/ryanhcode/sable/releases/tag/mc1.21.1-2.0.7-neoforge

## 已核查

- PhysicsPipeline、MassData、GenericConstraintHandle、BlockEntitySubLevelActor、BlockSubLevelAssemblyListener、SubLevelSerializer、SubLevelContainer、SubLevelPhysicsSystem 的 public 签名与本项目原用 2.0.3 比较，没有发现变化。此项不证明后端物理语义或存档兼容已验证。
- 2.0.7 jar 内包含 Rapier 2.0.7、Sable Companion 1.6.0、Veil 4.6.0；不额外手动塞入另一版 Veil。
- 上游要求 NeoForge 至少 21.1.228，模组最低依赖声明随之调整。
- Sable 声明范围收窄到 [2.0.7,2.1.0)，不声称支持尚未核查的下一次次版本。
- copyDevMods 将旧 Sable jar 移到 run/dev-mod-backups，避免两个 Sable mod ID 同时加载，不删除旧包。

## 必须继续验证

先在测试副本验证客户端加载、Simulated/Aeronautics 组合兼容、轴自由摆动/回弹/推拉/末端断裂、工具枪冻结，以及收纳释放、卸载重载和组装迁移。上游声明修复部分存储边界情况，但不能据此认为现有重复 UUID 或 plot 冲突会自动修好。不要首先用新版打开唯一原存档。

本轮没有执行 build、jar 或 jarJar，也没有打开原存档；编译与测试结果以本次任务输出为准。
