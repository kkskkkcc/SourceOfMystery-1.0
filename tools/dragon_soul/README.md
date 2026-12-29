# 龙魂模型与动作维护

龙魂是末地船上的持枪精英。她在桅杆旁的露天甲板刷新，每艘船只生成一次。末影龙死亡后的主岛出场演出属于传说中的黑龙。

## 长枪动作

仓库包含 25 段骨骼动作、动作混合系统、16 句日语配音和对应口型。发行包默认使用仓库中的 GeckoLib 模型。可选的蒙皮角色和长枪模型、贴图不随仓库分发，只有安装了兼容的本地资源时才会启用对应的蒙皮渲染和动作表。

使用 Python 3、NumPy 和 SciPy 运行 `python tools/dragon_soul/bake_lance_motion.py` 可以重新生成 `coralie.animation.json`、`coralie.animation.bin` 和 `coralie_clocks.animation.json`。生成器从 `dragon_soul.animation.json` 读取表情与口型。修改攻击节奏时同时核对 `DragonSoulBoss` 和 `SoulStrike` 的命中时刻。

待机与警戒时，持枪手固定在枪杆中点。动作表的 `RightForeArm.y` 单独记录长枪沿轴移动的距离，单位为模型单位（每格 16 单位）。数值 13 表示中握，0 表示进攻时的后握。切换动作时这个通道与手腕同步插值，枪尖拖尾跟随移动后的武器坐标。尾巴在骨盆空间叠加四节连续摆动，使用实体时间以避免切招时重置相位。

## 默认模型

默认模型来自 `F:\AAAmc模型自动化\1ba`：

- `models/main.json`：原始 106 骨骼、304 个方块。脸、身体、腿、长发、裙甲、翅膀和尾部相关骨骼均从此文件保留。
- `textures/default.png`：原始贴图来源；构建时在不改变原始 UV 细节的前提下生成 512×576 的紫红材质图集。
- `animations/boss.animation.json`：原始动作说明和骨骼约定，尤其是脸部、长发、腿、翅膀和武器的枢轴。

`generate_assets.py` 调用 `enhance_1ba.py`：以 1ba 的原始脸、身体、腿、头发和服饰骨骼为底，增加视频中可见的翅膀分层骨架、翼尖细节、嘴部细节和紫红材质层。没有替换身体骨骼，也没有使用 `2ba`/`4ba` 模型。旧的试验脚本保存在 `generate_assets_procedural_legacy.py`，不参与构建。

增强后的 GeckoLib 几何为 112 个骨骼、512 个方块；新增骨骼承担嘴部、翼尖、尾巴、前发和胸甲细节。

动作文件保留当前实体的触发名称和服务端命中时刻；新增的翼尖和嘴部骨骼有对应的平滑轨道。`longspear` 的原始立方体和 UV 保持不变，只把显示枢轴烘焙到 `RightHand`，移除了会导致武器绕远枢轴旋转的独立位移。

旧版模型的静态检查和姿态预览脚本分别是 `validate.py` 和 `preview.py`。这两个脚本不验证可选蒙皮模型的姿势。
