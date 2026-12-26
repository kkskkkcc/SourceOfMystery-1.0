# 神威天佑首次穿戴：登神

## 2026-12-26 · 五行归一与法相显现

已定版。交付文件为 `build/ascension/sourceofmystery-ascension-9f9c56b032c5.jar`，校验值见 `docs/releases/2026-12-26-ascension.sha256`。保留五行归位的圆形光球、细双环和紫电，王座和法相背后保留黑白神环。参考截图为 `12-trial.png`、`12bb-held.png`、`21b-approach.png` 和 `25-apotheosis.png`。

本节取代旧版坐上王座的结局。首次穿戴神威天佑触发，穿甲时拥有 2 级命令权限可运行 `/somdivinecg` 重看。Esc 可以跳过。王座保留原灰白模型，角色站在座前回眸。

| 时间 | 动作与镜头 |
| --- | --- |
| 0–16 秒 | 从当前世界穿云，远景展示地球全貌和晨光。地表采用 [NASA Blue Marble 东半球](https://svs.gsfc.nasa.gov/2915/) 4096 × 4096 原图，另绘动态云层与大气边缘。 |
| 16–36 秒 | 水、木、火、土、金依次从地表升起，分别进入角色周身轨道。 |
| 36–42.5 秒 | 五行轮展开，承受三次雷击。雷光和轮缘消退后抬起右手，五颗光核仍在周身。 |
| 42.5–50 秒 | 水、木、火、土、金每隔 1.24 秒依次出发，各飞行 1 秒。每颗光核落定后绕右掌上方同一中心旋转。镜头推近，五颗齐聚后再停留约 1.5 秒。 |
| 50–59 秒 | 左手合向右手，双掌留空。五色在胸前加速收紧，凝成光球后进入胸口。镜头震动跟随游戏的画面效果强度设置。 |
| 59–70 秒 | 玩家先收身后舒展，短暂上浮，再回落到台面。余光引向神阶，镜头从侧面绕到肩后。受雷至抬头之间为一个连续镜头。 |
| 70–78 秒 | 五阶共十次落脚，平台上再走三步收势。右脚上一级，左脚跟进，重心转移后继续。镜头由侧后方切到侧前方，每级首步触发对应的五行光环。 |
| 78–100 秒 | 接触神甲，完成着甲并查看臂甲。 |
| 100–125 秒 | 在王座前放慢脚步，头部先回望，身体转过 180°。摄影机拉远，七倍同皮肤法相显形。大神环先于法相绘制，肩颈附近留空。神威天佑自带的四层小环从着甲起跟随玩家转身，保留到最后定格。 |

神威天佑外圈五颗卫星与动画共用光核、细环和尾迹。内圈黑白星、待命锚点、攻击判定、伤害、耗能、冷却均保留。出击坐标通过现有卫星包发给穿戴者和观察者。网络协议升级到 20，联机时服务器和客户端需同时升级。

### 动作和素材

镜头和声音共用独立的单调时钟，单机暂停期间停止推进，服务端校时不会改变播放位置。右手位置从当前动画手臂的末端计算，兼容原版宽臂和细臂。融合期间头部追踪掌心到双手中间的移动焦点，光球入体时解除追踪。

登阶时从皮肤取腿部和裤子外层的 UV，沿髋、膝、脚底形成两段相接的表面。水平落点按台阶尺寸反推，抬脚不会再把整条腿的起点推上腰部。第三方护腿通常没有膝关节，穿戴护腿时按髋到脚底的直线适配腿长。登阶镜头先绘制舞台，再绘制前景人物。

五行光核恢复圆形光晕、旋纹和细环。元素归位时单独用旧版双环、旋转法印和紫电。光核、雷光和尾迹采样 [Kenney Particle Pack 1.1](https://kenney.nl/assets/particle-pack) 中七张透明纹理。[随包许可](https://github.com/Calinou/kenney-particle-pack/blob/master/LICENSE.txt) 为 CC0。来源与许可保存在 `assets/sourceofmystery/kenney-particle-pack.txt`。光球入体时，三层波面和 128 个独立运动的光点从胸口扩散，余辉再引向神阶。台阶模型导出后通过 `refine_stage.py` 对齐石面与金边，取消舞台额外发光通道。

虚影神轮由 Blender 三个独立的网格组成，导出到 `assets/sourceofmystery/geo/cinematic/eclipse.mesh`。王座与巨大法相背后的神轮统一用白黑配色。带尖饰的黑曜石外轮带有银白倒角，内侧为十二片银弧与白色月轮。背景月晕、镜头光斑与星尘采用中性白，保留深色云层。五行归位时用原有细双环，独立于这套网格，神威天佑随身小环的材质不变。三层按各自的角度展开，背光按世界空间的相机射线计算。金属反光、风暴和月晕对应 `divine_metal` 与 `divine_sky` 两组着色器。法相使用 `divine_spirit` 着色器，按皮肤透明度裁剪，侧光随视角变化。让头部在神轮展开前显实，避免眼睛被背后亮边干扰。原型花环已移出发布包。模型源文件位于 `F:/ChatGPT/我的世界神秘之源模组开发/modeling/divine_eclipse/blender/eclipse.blend`，同目录的 `eclipse.py` 可用 Blender 5.2.2 重建模型并导出到上一级的 `export` 目录。

攻击拖尾随出击、盘旋、返回三个阶段采样。每颗卫星最多保留十个已有的服务器位置，拖尾最长约 5.8 格。跨维度、位置大幅跳变、重新待命、卸甲时清空。第一人称隐藏待命光核，远处只显示精简效果。对照测试只更换旧测试包中用于计时的类，固定分辨率和帧率上限，按空闲和战斗分别统计全帧及 AFTER_ENTITIES 事件的耗时。事件耗时包含同阶段其他处理器，不等同于独立 GPU 耗时。

### 重做与检查

在项目根目录使用 JDK 17，临时目录指向 F 盘。音频生成以 `build/gear-perf/sourceofmystery-gear-performance-8b3a5a488893.jar` 为基准，避免在已平衡过的音频上重复处理。仅更新角色情景时无需重做地表。独立云层由 `weather_shell.py` 生成。

```powershell
python tools/divine/author_ascension.py
python tools/divine/mix_ascension.py
python tools/divine/cg_contacts.py
python tools/divine/verify_finale.py
.\gradlew.bat build shaderCheckJar --offline --console=plain
```

以下为本次验证所用命令。需要已有的测试依赖和对照目录 `lotusgold-control`。复测时使用新标签，并在最后一条命令同步替换标签，以保留发布时的截图和计时记录。

```powershell
$mods = 'build/energy-gear/reach-preload/mods'
$runner = 'tools/outsider/run_oculus_smoke.py'
python $runner --divine-cg --test-mods $mods --width 1600 --height 900 --label seal --vanilla --video
python $runner --satellites --test-mods $mods --width 1600 --height 900 --label seal-motion --vanilla
python $runner --divine-cg --test-mods $mods --width 1600 --height 900 --label seal-shader
python $runner --energy-gear --test-mods $mods --vanilla --label seal-gear
python $runner --gear-perf --label seal-perf
python tools/divine/verify_manifestation.py seal --shader seal-shader --satellites seal-motion --baseline lotusgold-control --gear seal-gear --perf seal-perf --package
```

正式 JAR 与各测试包逐项比对。预览视频使用游戏实时画面，音轨按打包 OGG 和事件时间合成。测试客户端总音量为零。检查记录见 `docs/releases/2026-12-26-ascension.json`。

## 历史版本

首次穿戴原 `sourceofmystery:divine_blessing_chestplate` 时，由服务端确认并向穿戴者单独发送 CG。只有该玩家调用摄像头；宇宙、天阶、悬浮胸甲和王座均为客户端舞台，不向世界放置方块或实体。玩家真实坐标保持原地，动画期间停止移动并阻止伤害及交互，结束恢复摄像头类型、视线、GUI 和原重力状态。

## 节奏与重看

全长 68.7 秒。0–8 秒从真实地表加速升空、穿云、显出地球弧面并拉远至轨道；8–18 秒在 NASA 地球外环绕并给玩家近景；18–23 秒揭示白色五阶；23–35 秒拾级而上；35–40 秒面对悬浮神甲；40–47 秒双手触甲；47–51 秒神光授甲并获得「登神」；51–59 秒观察身体；59–65 秒转向王座；65–68 秒凝视定格，随后黑场回到原地视角。

升空前段摄像头实际升离玩家所在地，同时俯视逐渐缩小的地形。2.35 秒开始进入有双层流动纹理的云带，3.6 秒在云中衔接本地球体场景，随后显出同一颗 NASA 地球的地平线、大气薄边及逐渐出现的星空。3.6–8 秒连续沿球体径向拉远，再把视线从地球弧面转向玩家；8 秒的眼位、视线及 FOV 与后续环绕机位连续。已删除旧版进入宇宙前的黑场遮罩，不再直接由高空黑场切到外太空。云中坐标衔接仍存在，真实世界没有被弯成球体。

玩家 CG 身体单独烘焙原版普通/纤细 PlayerModel，使用本人的皮肤及皮肤外层。原生装备和注册的附加渲染层继续绘制，过滤 MMD 身体替换层。Curios 等附加层接口有保留，但完整整合包的实际饰品效果仍须运行确认。

首次标记为神秘之能玩家持久数据中的 `divine_blessing_first_equip_v1`，重穿不会自动再播；原有数据克隆路径保留该标记。动画中按 Esc 可跳过。拥有 OP 2 权限、穿着胸甲时使用 `/somdivinecg` 可重看。异常退出有持久化重力恢复收据，下次登录清理；超时、死亡、换维度及退出也清理会话。

成就是服务器真实持久进度 `sourceofmystery:ascend_divinity`，并有本地六秒彩虹「登神」提示。动画音频包括升空、宇宙合唱/钟鸣、天阶显现、石阶脚步、触甲、授甲神光、装甲合身和王座低鸣八组原创程序音效。

## 用户提供的王座与最终比例

使用 `神秘之源素材/王座.zip` 内唯一的 `madmaggie_throne_01_static_LOD0.obj.glb`，保留原模型的 1713 三角面拓扑、5139 顶点及 UV；不再使用先前自制的 217 Cube 王座。原 GLB SHA256 为 `54d6aa4e2b458b9f2905e66677ffb417346336de95b7ac931eb5207b9266c925`。压缩包没有附带许可文件，不将此模型标为本模组原创。

按用户“比人大太多”和“只能灰白色”的要求，王座由原来 4.65 米高改为 **宽 1.65 × 高 2.30 × 深 1.50 米**。高度约为 1.8 米玩家的 1.28 倍，底座深度也收短，座面与扶手恢复接近人物可使用的体量。非等比缩放用逆转置矩阵处理光滑法线，UV 不改变。王座放在玩家终点身后 3.9 米，最终机位及头部朝向同步调整。

源贴图字节保留，游戏内材质转换为中性灰白：框架偏白，座面及靠背中灰，雕刻阴影深灰；所有输出像素 R=G=B，没有浅金、蓝色或其他彩色染色。纹理重载时动态材质自动失效重建。

GeckoLib 的标准 JSON 不接受此 GLB 的任意三角网格，因此以 `DivineThroneModel` 将顶点流烘焙为 GeckoLib GeoCube/GeoQuad，末顶点复制使第二个三角形退化，保留原始拓扑；通过 GeoObjectRenderer、骨架缓存和每顶点光滑法线渲染。运行资源为 `geo/cinematic/divine_throne.{geo.json,mesh}`，有单根骨与空闲控制器。`tools/divine/import_throne.py` 可从源 ZIP 重建；报告在 `art/divine_cinematic/imported_throne/import-report.json`。**不要再运行旧的 `generate_divine_throne.py` 覆盖导入版。**

地球采用 NASA Blue Marble 原始 2048×1024 图像，RGBA 转换保留 RGB 像素；来源与署名随纹理附在 `textures/cinematic/divine/CREDITS.txt`。官方来源：https://svs.gsfc.nasa.gov/2915/ 。其余舞台纹理和音频可由 `tools/divine/generate_cinematic_assets.py` 重建。

## 构建、验证及边界

最终升空构建日志为 `build/divine-cg-ascent-silent-final-build.log`，原生游戏测试/录像目录为 `build/divine-cg-smoke/earth-ascent-silent-final/`。完整正常速度播放通过：首次穿戴、真实位置不变、摄像头/视线/GUI/重力恢复、第二次穿戴不重播、实际获得成就及升空/环绕机位连续性均通过，14个关键镜头含四个新增云层/地球过渡截图。测试主音量确认为0。地球弧面/拉远/轨道镜头实际捕获时间为4.913/6.407/7.808秒，所有升空关键镜头延迟不超过0.5秒。4020帧，中位16.7026ms，P95 18.6122ms，但仍有单帧814.8904ms峰值，不能宣称完全没有卡顿；报告 `divine-cg-verification.json` 保留实际值及截图时间。不能把视频的60fps编码参数当作实际运行帧率。

完整预览为 `art/divine_cinematic/divine-ascension-earth-ascent-preview.mp4`，前10秒单独预览为 `art/divine_cinematic/divine-earth-ascent-first-10s.mp4`。预览保留原创音轨，完整文件所有视频帧与音频解码检查通过，记录 `build/divine-cg-ascent-preview-checks.json`。仅导出，未自动播放声音。

上一灰白王座版 `gray-throne-final` 是64.7秒版本，已完整正常播放通过；先前 `supplied-throne-review` 是旧大尺寸彩色材质诊断截图；`epic-final` 和 `throne-review` 仍是被用户否定的自制椅子版本，不可混称为最新版。

`earth-ascent-final` 是升空改动首轮失败记录：完整画面录制后，恢复视线的测试断言失败，保存了 `Player view direction changed` 报告，不能当作通过。后续在玩家鼠标转向调用前消费正常鼠标增量并阻止 CG 期间转头，结束时再次恢复视线，避免黑场恢复的短间隔被鼠标改变方向。测试改为对比实际动画启动收据的视线，并按角度环绕差比较，而不是对比服务端收到装备请求前的客户端快照；失败时保留期望/实际角度。Earth 材质使用线性采样，改善近景 NASA 图像的硬像素边。

`earth-ascent-polished` 功能通过但有1.456秒单帧峰值，部分过渡截图延迟，不能当作最终升空镜头验收。随后缓存天空/地球单位球几何，去掉大气层逐顶点临时Vec3分配，镜头开始前预载纹理和灰白王座动态材质。`earth-ascent-release` 开头镜头仍超时失败，发现测试录像器在动画开始后初始化，现改在服务端穿戴前准备PBO/外部编码器；这项修正只在测试夹具，不进入正式包。最终 `earth-ascent-silent-final` 保留0.5秒镜头迟到断言且通过，未放宽成不检查。旧失败报告及录制保留。

按用户新要求，之后所有测试客户端默认主音量 0。两个隔离启动器都写入 `soundCategory_master:0.0`，不修改真实游戏实例的音量。正式 CG 仍有完整声音，预览视频保留音轨供用户自行检查；测试报告单独记录测试主音量为 0。

实际测试环境为 Forge 47.4.20、GeckoLib 4.8.4、Embeddium、Oculus（关闭光影），隔离测试世界。没有进入用户存档，也没有运行完整约 310 模组整合包；不能据此宣称已验证所有饰品、MMD 替换或所有光影组合。Esc 跳过、断线/重登恢复和多玩家摄像头隔离有实现，但尚未单独实机覆盖。

`tools/divine/release_cinematic.py --install` 以安装前肩部修正包 `3fd5ed68...` 为基线，验证原有盔甲/神环/Boss/音频/恢复逻辑/抽奖/附魔台资源逐字节保留，仅允许 CG 注册、网络、客户端材质重载和仪式互斥守卫等既有类变化。旧语言键、声音键、Mixin 设置与映射必须完整保留，诊断与录像类禁止进入正式包。网络协议升至 8，联机服务端和客户端均需更新。安装使用 `.updating` 临时文件与原子替换，保留旧包备份；完整 SHA256 和两实例路径见 `build/divine-cg-release-checks.json`。

最终双实例均安装：40,713,261字节，SHA256 `c5f6a2b6a8e1ee19e4073e30f9a4d4217d2f9b3b18b43933fa494a60d5e13bf3`，无待替换文件。额外对比上一灰白王座版 `305aa53a...`，王座模型/渲染类/材质类/几何/UV/源纹理逐字节保持。完整正式包的生产条目与本次实际测试包一致。重启游戏生效；已看过首次CG者可穿戴胸甲用OP2命令 `/somdivinecg` 重看。

## 后续宇宙升空 CG 参考

用户指定参考：[轨道炮作者最新武器——SS-06 Gravitia](https://www.bilibili.com/video/BV1NZxv6rEwJ/)，并要求后续模组中同类震撼升空 CG 都可学习该参考。后续修改应先观看参考中实际的运镜、速度和空间尺度，再做自己的镜头设计，保留地表→高空→星球弧面→太空的可见连续过程。这里记录的是用户的审美方向，未引入该视频的模型、音频或代码。

本轮访问边界：浏览器成功读取视频页面及标题，但截图/播放器控制连续超时，公开元数据接口返回 HTTP 412，未完成逐帧观看。不能宣称已经复刻、完整分析过视频，也不能根据标题编造具体镜头。当前修改根据用户明确指出的地球过渡缺失来实现，后续能正常播放参考时再补充具体镜头分析。

## v3：人物表演、运镜与舞台模型（2026-11-06）

按新要求重做人物动作、舞台模型和运镜。升空（0–8 秒）、地球、王座、声音、成就、首次穿戴与重看逻辑不变。

- **关键帧轨道**：人物位置、朝向、六个身体部件的旋转和镜头都写在 `assets/sourceofmystery/cinematic/divine_ascension.json`，以剧情时间 20 Hz 采样。相同时间戳的两帧表示镜头切换。缺少该文件时自动回退到旧公式。
- **人物表演**：太空中低头看地球后抬眼；天阶升起时后仰；按左右交替抬腿、摆臂和前倾走上五级台阶；在神甲前手按胸口，再右手先行、双手触甲；授甲时离地约 0.3 米、张开双臂、仰头；随后察看护手和胸甲，站定；走三步到王座前，转身坐下，双手放上扶手，平视前方定格。
- **运镜**：环绕（4–8 秒，与升空衔接连续）、面部推近、天阶低角度揭示、登阶侧面跟拍、阶顶迎面英雄镜头、越肩看神甲、侧面触甲、授甲低角度弧线环绕、察看正面与俯视、跟随走向王座、王座正面缓慢后拉并收窄视角。
- **舞台模型**：原先的方块台阶替换为 GeckoLib 模型 `geo/cinematic/divine_stage.geo.json`：白玉台阶、金色踏步包边、每级云纹望柱与发光宝珠、斜向金栏杆、到达台太极圆盘、王座平台金边和八卦日芒地纹。台阶仍按原时序逐级升起。

生成与预览：

```text
python tools/divine/generate_cg_stage.py
python tools/divine/author_ascension.py --preview
```

`author_ascension.py` 定义动作与镜头，`preview_ascension.py` 生成离线透视预览拼图（`tools/gear/out/ascension_sheet.png`，不是游戏截图）。实机截图由 `gradlew runClient -PgearCheck` 在静音隔离世界中录制。

## v4：音效重做（2026-11-07）

全部音效按"玩家走近神甲并成神"的主线重新合成，均为原创程序音频。和声从 D 小调开始，在授甲时转为 D 大调。

| 剧情时间（秒） | 音效 | 内容 |
| --- | --- | --- |
| 0 | `ascent` 升入天外 | 渐强风声与低频上扬，进入太空时风声骤停，一声高音钟鸣 |
| 4 | `void` 寰宇寂静 | 低沉合唱长音与零星星光钟声 |
| 8.2 | `call` 神甲召唤 | 神甲首次出现时的三音钟声动机与远处人声 |
| 10 | `stairs` 天阶凝结 | 上行水晶琶音与石质低鸣 |
| 12–32 | `step` 踏上天阶 | 每一步对应一次脚步：登阶五步、平台两步、走向王座三步、转身两步 |
| 12 | `approach` 趋近神甲 | 随登阶逐渐增强的合唱：Dm、B♭、Gm，触甲前停在 A 和弦 |
| 18.8 | `heart` 心跳 | 手按胸口时的心跳，逐渐加快 |
| 22.05 | `touch` 触及神甲 | 玻璃般的钟声，随后吸气式渐强直到授甲 |
| 24.1 | `bestowal` 神光降临 | D 大调合唱绽放、低频下沉、钟声与亮音 |
| 25 | `armor` 神甲合身 | 甲片逐片扣合的金属声与共鸣 |
| 25.5 | `divinity` 登神 | 持续的大调圣咏与缓慢钟声 |
| 32.5 | `throne` 端坐王座 | 低沉终止和弦与最后一声钟鸣 |

音效触发时间写在 `cinematic/divine_ascension.json` 的 `cues` 中，由 `tools/divine/author_ascension.py` 生成；缺少该数据时使用代码中的默认时间。音频由 `tools/divine/generate_cg_audio.py` 生成，需要 Python 3、NumPy、SciPy 和 ffmpeg（优先使用 PATH 中的 ffmpeg）。脚本同时写入 `sounds.json`、中英文字幕，并在 `art/divine_cinematic/divine-first-equip-soundtrack.wav` 输出完整预览混音。`generate_cinematic_assets.py` 现在只生成纹理。人物动作、运镜和舞台保持 v3。

## v5：接触贴合（2026-11-08）

人物与舞台、神甲、王座的接触按实际几何求解，不再凭估计取值。

- **手持物**：CG 中不渲染玩家手中的物品，仪式全程空手进行。
- **躯干**：躯干绕髋部转动，头和双臂随之移动，前倾或后仰时腰部与肩部不再出现缝隙。
- **登阶**：支撑脚始终踩在台阶上，迈步脚抬腿越过台阶边缘，不再穿入台阶。轨道新增 `rightLeg.lift`、`leftLeg.lift` 两列，表示腿部上收的像素量。
- **触甲**：站位后移，双手恰好贴上悬浮神甲胸前，不再插入其中。手按胸口改为右手先抬向神甲，因为直臂无法触到自己胸口而不穿模。
- **察看护手**：先抬臂再横移，手臂不再穿过胸口。
- **王座**：先退到座前，双手抬上扶手，再坐上座面；大腿水平贴合座面，后背和后脑贴住靠背，双手落在扶手上。

`tools/divine/cg_body.py` 复现游戏内的人物运动学，并提供盒体碰撞和王座网格射线检测。`author_ascension.py` 在生成轨道前用它求解站位、抬臂角度、座位和扶手姿势。检查报告：

```text
python tools/divine/cg_contacts.py
```

报告中负值表示穿入。当前结果：脚不穿入台阶，双手与神甲、后背与靠背、手臂与扶手的间隙均为 0–4 毫米；手臂与躯干的重叠不超过 1.7 厘米，只位于原版模型的肩关节处。

