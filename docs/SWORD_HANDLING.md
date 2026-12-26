# 剑的持握与比例

本次标准由用户明确指定：五把模组剑整体放大，刀锋朝外；握持视角和模型角度参考原版剑。

原版参照为当前 Minecraft 1.20.1 客户端的钻石剑：diamond_sword.json 继承 item/handheld。实际依赖中的 handheld.json 已读取并保存在 build/weapon-visual/vanilla-handheld.json；四种手持情境的 rotation、translation、scale 逐字段对齐原版。GUI、掉落物、展示框仍使用已有独立显示参数。

模组剑是沿 +Y 建造的立体 Geo 模型，原版剑是位于物品平面的斜向贴图，不能仅复制角度而忽略坐标差异。SwordItemRenderer 专门处理持握情境，把剑的长轴、刃面和握柄中心映射到原版物品坐标。原版实际烘焙顶点与纹理 UV 的对应关系通过隔离客户端导出核对，避免只按贴图外观猜测坐标正负。

剑柄中点沿用建模脚本 tools/gear/kit.py 中的 geo Y=-4，放大围绕该点进行。几何缩放0.70与原版手持缩放组合后，第一人称有效缩放0.476（此前0.36），第三人称0.595（此前0.5）；这是模型比例，不是屏幕像素长度。原有剑身/纹理/发光遮罩、攻击范围、伤害、冷却和物品能力均沿用，法杖与胸甲不套用剑的坐标补偿。

验证使用静音隔离客户端，按五把剑、左右惯用手、双持、第三人称、挥动、背包和原版钻石剑参照截图核对。测试脚本每张截图记录并检查客户端实际选中物品与惯用手；截图完成前服务端保持当前测试阶段，避免渲染卡顿跨过场景边界。自动控制不是物理输入或用户外观验收。

最终 final-native（1280×800）与 final-shader（1905×1016，匹配用户截图尺寸）均 WEAPON_VISUAL_OK，每轮29张原生截图。28号截图在相同手臂姿势下，左侧盔甲架持原版钻石剑，右侧持神威天罚，检查向外的刀刃与握柄对位；另有实际玩家四套原版参照、五剑左右手、双持与挥动截图。主体朝向固定，避免第三人称身体插值造成错误角度对比。原版烘焙顶点和UV回算长轴为(0.7071,0.7071,0)，与Geo模型的-45°坐标补偿一致。

最终候选 build/weapon-visual/sourceofmystery-vanilla-sword-handling-0b29d80a8464.jar，57,699,220字节，SHA256 0b29d80a84647820623949d7e81845a4db0c306556897ba4f2c9a508d0e26c7f。相对立体生命宝石候选19bd0a6abd86，仅改剑的显示JSON与剑的客户端渲染器工厂，并新增SwordItemRenderer；玩法class、已有几何/贴图/生命HUD和其他渲染器保持。两轮实测包的全部生产条目与候选一致，测试夹具不进入生产包。审计 tools/outsider/audit_sword_handling.py；完整回执 docs/releases/2026-11-18-sword-handling.json。尚未安装到正式实例或推送，外观待用户验收。

复现入口为 tools/outsider/run_oculus_smoke.py 的 --weapon-visual；原生截图及日志保存在 build/weapon-visual-smoke/<label>，构建与发布审计保存在 build/weapon-visual。初始 baseline-native 的热栏选择不同步导致错误展示同一把剑，后续 baseline-fixed-native 已修正；adjusted-native 的13号场景发现渲染跨阶段的夹具竞态，现已采用截图完成握手。旧目录保留，不把这些中间结果用作最终验收。
