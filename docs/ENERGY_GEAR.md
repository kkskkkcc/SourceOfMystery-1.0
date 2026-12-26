# 神秘之能护盾与剑伤

## 结算规则

| 胸甲 | 流光 | 抵消 1 点伤害的能量 | 武器 | 每增加 1 点伤害所需持有量 |
| --- | --- | ---: | --- | ---: |
| 暗源之甲 | 紫色 | 100 | 暗源之剑 | 100 |
| 始源龙甲 | 橙色 | 10 | 始源龙剑 | 10 |
| 神威天佑 | 淡白色 | 10 | 神威天罚 | 1 |

三把高阶剑默认关闭能量增伤。手持右键切换，快捷栏上方显示“已开启能量增伤”或“已关闭能量增伤”。开关随物品保存，长按只切换一次。关闭时保留原命中特效及神威天罚的天雷。

神秘剑与灵源剑不提供能量增伤。五把剑主手携带时都给 Forge 的实体触及距离加 7 格，默认生存距离为 10 格。判定使用准星与碰撞箱的交点，并保留墙壁遮挡。方块交互距离不变。其他模组的距离属性与创造模式加成都可以叠加。

服务端在 LivingDamageEvent 的 LOWEST 阶段处理护甲、药水和吸收生命结算后仍将扣除的生命。只对 Player.attack 的主目标加伤，横扫副目标、卫星、箭、持续伤害和天雷不触发。按命中时的神秘之能除以对应持有量并向下取整，最多补到致死伤害。增伤本身不会扣能。

例如暗源剑持有 1000 点时每击最多增加 10 点伤害。普通攻击后目标只剩 5 点生命时，追加 5 点并保留 1000 点能量。击杀回能按配置另算。神威天罚的延迟天雷是独立技能，目标存活时仍按配置尝试召雷。

被攻击者的每次伤害先合并剑伤，再判断神威天佑是否会致死。致死时若付得起 divineBlessingBlockCost（默认 1000），免除整击，保留旧粒子，同一击不再扣普通护盾费用。关闭或付不起保命时回退普通护盾。其余伤害只按点扣能。护盾不足时已有常驻免疫、护甲属性与卫星规则不变。

## 客户端

物品栏与快捷栏使用基于原模型预先绘制的静态图标。手持、背包角色、世界和展示框使用独立的立体模型。刀鞘、挥刀、流苏和流光继续动态绘制。

标准和细臂玩家以原版六个身体部件的当前姿势绘制流光，使用当前资源包的实体附魔纹理。自己根据已有能量同步显示，旁观者只收到开启状态。联机双方需要协议 19。五件胸甲、五把剑、超位权杖均有中英文物品提示。

神威天佑保留普通击退事件和爆炸保护，额外阻止 Entity.push 的直接推力（也包括实体挤推），并跳过模组法球、龙魂和神威天道攻击直接写入的击飞速度。没有每帧归零玩家速度。暗源和始源龙甲分别保留 25% 和 50% 击退抗性。其他模组直接改速度、传送、抓取、牵引等不保证免疫。

## 复测

在项目根目录以 Java 17 离线构建。战斗回归使用独立的 Forge 47.4.20 和本地光影依赖。性能对照和地狱测试使用 Forge 47.4.21、Java 21、整合包的模组副本、独立配置与新建测试世界，运行前需保留旧版对照测试包。重复测试时使用新的标签。

```powershell
.\gradlew.bat build shaderCheckJar --offline --console=plain --no-daemon
python tools/outsider/run_oculus_smoke.py --gear-perf --eye-target pack --gear-baseline --heap-mb 5400 --label pack-base
python tools/outsider/run_oculus_smoke.py --gear-perf --eye-target pack --heap-mb 5400 --label pack-preload
python tools/outsider/run_oculus_smoke.py --energy-gear --test-mods build/energy-gear/glint-native/mods --vanilla --label reach-preload
python tools/outsider/run_oculus_smoke.py --energy-gear --test-mods build/energy-gear/glint-native/mods --label shader-preload
python tools/outsider/run_oculus_smoke.py --nether-travel --heap-mb 5400 --label nether-preload
python tools/outsider/audit_gear_perf.py pack-base pack-preload reach-preload shader-preload nether-preload
```

测试关闭击杀回能和自然回能，分别检查三种能量倍率、重复攻击、护盾阈值、原有致死抵挡及召雷。用劫掠兽验证 9.75 格内命中、10.4 格外未命中、实体被墙阻挡以及空手恢复 3 格。对神威天道的移动测试使用静止、低处和被击飞的模拟目标。地狱测试检查 NeoJenny 的同步和异步生成判断，并分 9 站验证客户端收到新区块。
