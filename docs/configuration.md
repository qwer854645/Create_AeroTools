# 服务端配置说明

配置文件为 `createaerotools-server.toml`，实际路径以运行日志为准；当前开发运行使用 `run/config/`。修改后重新进入世界。键名和所在分组暂不重命名，保留已有自定义数值；NeoForge 可能清除已移除的未知键。

## 日常使用

### 普通轴（`[drive]`）

- `maxDistance=8`：黄铜轴初次连接距离。
- `andesiteMaxLength=8`：安山轴连接距离及拉断长度，0 不限制。
- `brassBreakPercent=150`、`brassMinStretch=2`：黄铜拉断长度取“连接长度的 150%”和“连接长度加 2 格”的较大值。
- `stiffness=80`：黄铜回弹刚度。
- `damping=12`：黄铜伸缩减振。
- `maxForce=400`：普通轴轴向作用力上限，亦限制安山轴阻尼作用；0 仍使用安全上限 400，不是无限力。
- `driveAndesiteDamping=2`：安山轴伸缩阻尼，0 关闭，无回位弹簧。
- `driveJointFriction=1`：普通轴相对旋转摩擦，0 关闭，不锁朝向。

### 气动轴（目前仍位于 `[drive]`）

- `pneumaticBrassMaxLength=8`、`pneumaticAndesiteMaxLength=8`：各材质最大连接距离、机械行程。0 取消上限，但控制目标仍最多 1024 格。
- `pneumaticActuationSpeed=2`：目标推进速度（格/秒），不是实际动作速度保证。基础力计算也参考此值，不能视为完全独立的速度旋钮。
- **`pneumaticArticulatedStrength=1`：常用推拉力度倍率。通常只改这一项调力度。**
- `pneumaticArticulatedDamping=1`：独立轴向减振倍率，0 关闭。
- `pneumaticJointFriction=1`：相对旋转摩擦，不直接阻止纯轨道摆动。
- `pneumaticBreakingForce=64000`：末端负载达到此强度立即断裂，独立于推拉力度。

断裂负载按固定 0.01 秒材料标定间隔计算，而非当前求解子步；实际末端施力另按求解 dt 稳定化。相同瞬时状态不再因改变子步而更换断裂阈值，但实际运动与到达阈值的采样时刻仍可能不同。
- `pneumaticRedstoneCombine=HIGHEST`：两端红石取强信号；LOWEST 取弱信号。
- `pneumaticBreakPercent=200`：超过最大行程此百分比的绝对长度兜底拉断；末端负载断裂可能先触发。

## 进阶调校（一般不需要改）

- `pneumaticForceMultiplier=4`：基础加速度增益，受内部上限影响，并非最终力度倍率；还影响旧实体气动杆。为兼容保留。
- `pneumaticGuideMaxForce=64000`：历史键名，当前是气动中心弹簧基础力上限，最终上限乘 `pneumaticArticulatedStrength`。
- `pneumaticForceRampSeconds=0.5`：普通轴和新气动轴的出力/阻尼过渡时间，0 立即变化。
- `pneumaticEndStopStiffness=128000`、`pneumaticEndStopDamping=2000`：机械行程末端弹性和阻尼。更改会影响末端恢复与断裂表现，不能等同于主动推拉力度。

## 旧模型兼容

- `shaftRadius=0.125`：只对旧实体气动杆碰撞体有效，新普通轴和自由铰接气动轴均无杆身碰撞。
- `pneumaticGuideOverloadSeconds=0.5`：只对旧实体气动杆的累计超载有效，新气动轴不使用此倒计时。
- `maxAngle=45`：仍用于初次连接朝向容差，旧实体气动杆另外用作关节角度限制；不是当前自由轴的运行摆角限制。

## 调试

- `pneumaticDiagnosticPort=""`：默认关闭，填端口 UUID 才记录其连续运动数据；日常无需启用。
- 已移除 `pneumaticGuideMaxAcceleration`：当前源码没有读取它，保留该项不会改变任何受力或断裂行为。

## 其他分组

`[capsule]` 的大小、范围、转速/应力门槛及其上限仍分别有效，本轮不合并。`[tool_gun]` 的范围、消耗、刚度、阻尼和力上限也仍有效；其中刚度/阻尼属于进阶项，范围与消耗属于常用项。为避免改变已验证的手感，本轮不将这些有效参数硬编码或删除。
