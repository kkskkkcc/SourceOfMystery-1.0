# 装备免疫与高阶生命条

## 免疫行为

免疫在攻击或效果施加时拒绝，而不是受到攻击后只取消扣血、每秒再清状态。灵源秘甲及以上通过原版实体 `fireImmune()` 在客户端和服务端同时免疫着火；正数燃烧时间不能写入，保留原版负数着火冷却。原版第一人称火焰遮屏和第三人称身上火焰都遵循这一判定，地上的火方块仍正常显示。

各档原有免疫范围保持：灵源免火；暗源额外免凋零状态/伤害与凋灵头伤害；始源龙甲和神威天佑免所有 HARMFUL 状态，额外免龙息伤害；神威天佑免费远程免疫。被免疫攻击在 LivingAttackEvent 阶段取消，避免原版受伤动画、声音、无敌帧和攻击击退。MobEffectEvent.Applicable 拒绝相应状态，玩家 tick 开始/结束处理穿甲前已有状态以及同步残留。卫星对攻击者的记录仍能接收取消事件。

暗源/龙甲远程减伤、神威其他伤害的能量抵挡仍沿用原规则。本次没有把玩家切成创造模式或给予全部伤害免疫；没有扩展原先未声明的冰冻、虚空、自定义强制位移等免疫。直接绕过原版攻击/状态 API 的第三方实现未穷举。

## 生命 HUD

始源龙甲和神威天佑保留底部 10 颗原版红心（20 点生命）；额外生命单独显示在红心上方，护甲条使用 Forge 的 leftHeight 排在新增行上方。

| 装备 | 每格生命 | 默认额外生命 | 外观 |
|---|---:|---:|---|
| 始源龙甲 | 10 | 100，10 格 | 橙色像素菱形 |
| 神威天佑 | 20 | 200，10 格 | 黑色生命格，紫色斜向流光 |

显示真实当前生命和上限，不修改实际生命属性或伤害结算。生命超过 20 的部分填充装备生命格；受伤时先减少上行，低于 20 时减少红心。不足一格按比例自下向上填充，空格保留暗轮廓。神威流光仅在已填充的区域内移动；用像素遮罩实现类似附魔的效果，无新增图片或着色器资源。

吸收生命单独显示金色格，每格同档位单位，并继续为护甲条预留空间。其他来源令上限继续增长时每行最多 10 格，按实际上限增加行数。像素遮罩使用 GUI 缓冲批量提交，避免逐像素刷新绘制。低阶装备继续使用原版生命条；卸下高阶装备恢复原版；遵循 F1、创造/旁观模式和生存 HUD 的显示条件。没有改动饥饿、氧气、经验、坐骑生命或神秘之能 HUD。

## 实现参考

以本机构建实际依赖的 [Forge 1.20.1-47.4.20 源码包](https://maven.minecraftforge.net/net/minecraftforge/forge/1.20.1-47.4.20/forge-1.20.1-47.4.20-sources.jar) 中的 MobEffectEvent、ForgeGui 和 VanillaGuiOverlay 为依据，使用公开事件及 leftHeight 布局接口；额外通过本地映射字节码核对 Entity.isOnFire、displayFireAnimation 和 setRemainingFireTicks。参考 [Forge 的 Applicable 事件说明](https://github.com/MinecraftForge/MinecraftForge/blob/1.20.x/src/main/java/net/minecraftforge/event/entity/living/MobEffectEvent.java)。未复制外部模组代码或新增外部资产。

## 复现

```powershell
.\gradlew.bat build shaderCheckJar --offline --console=plain --no-daemon
python tools/outsider/run_oculus_smoke.py --armor-immunity --vanilla --label batched-final-native
python tools/outsider/run_oculus_smoke.py --armor-immunity --label batched-final-shader
python tools/outsider/audit_armor_immunity.py
```

使用隔离存档和离线测试角色，MASTER=0。检查裸装/秘源/灵源/暗源/龙甲/神威/卸甲、实际火焰与岩浆接触、免疫攻击无受伤反馈、全部注册状态的可施加性与益处状态保留、零能量免疫、客户端燃烧判定、满血/部分生命/吸收生命与卸甲 HUD。截图由原生客户端绘制；自动测试不等于用户外观验收或真实双客户端测试。最终构建、SHA256、逐条目核验和运行状态见对应发布回执。

## 2026-11-18：立体切面外观

用户否定初版菱形外观后，新增 FacetedHealthGem：橙色菱形使用凸起中心、分面明暗、窄高光、深色腰线和偏移投影；神威黑色格使用八边斜切面与暗色中心，保留只在已填充区域移动的紫色光带。以 32 单位的矢量切面映射到 7.5 GUI 像素，不再用初版的 7×7 色块。图形仍批量提交，部分生命通过真实多边形裁切保留切面，不改变每颗10/20血或各行布局。

faceted-native / faceted-shader 两轮静音隔离客户端各28张原生截图与原有免疫/HUD检查通过；像素检查确认多组亮/暗面颜色、两个时刻的流光变化。相对1a5d3557989b仅修改HUD class并新增切面绘制class，原有资产和玩法class逐字节保留。独立候选 build/faceted-health/sourceofmystery-faceted-health-19bd0a6abd86.jar，SHA256 19bd0a6abd8630ec213a4d7dded0c9e04a7612c8f869dc33d31e6c2731cf0f18；回执 docs/releases/2026-11-18-faceted-health.json，审计 tools/outsider/audit_faceted_health.py。此候选尚未安装；外观待用户确认。
