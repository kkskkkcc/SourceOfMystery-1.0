# 秘源剑的唐刀模型与动作

在「神秘之源」创造物品栏领取秘源剑，或执行 `/give @s sourceofmystery:mystery_sword`。秘源剑使用唐刀模型，基础伤害 8、攻速 1.6，拥有无限耐久。旧存档里的 `sourceofmystery:tang_dao` 会迁移为秘源剑。

灵源秘剑（`sourceofmystery:spirit_source_sword`）使用绿宝石唐刀及配套刀鞘，和秘源剑共用同一套动作。灵源秘剑的基础伤害为 13、攻速为 1.8，命中叠加 10 秒燃烧，拥有无限耐久。

暗源之剑（`sourceofmystery:dark_source_sword`）使用血晶唐刀和玄黑血纹鞘，也共用上述动作。基础伤害为 48、攻速为 2.0，命中分别叠加 10 秒燃烧和凋零 I，拥有无限耐久。刀身用半透明 OBJ 渲染，握柄和刀鞘的血纹按 80 游戏刻循环流动，鞘面三颗红宝石一直发光。切换至暗源之剑时会触发一次 17 游戏刻的护手至刀尖扫光，鞘会遮住已插入的刀身。

## 第一人称动作

- 出鞘时单手正握。手臂使用 Minecraft 皮肤和原版手臂尺寸，前臂方向和刀身方向分别设定，刀柄在挥斩时跟随拳心。
- 拳头沿画面边缘移动，刀身负责扫过准星，因此手臂只露出前臂一段，手臂顶端始终在画面外。
- 切到秘源剑时，左手抬鞘，右手把露出的刀身沿鞘轴送入，再回到右侧。过渡持续 13 个游戏刻（正常速度 0.65 秒），期间按攻击会在过渡结束后接拔刀。
- 收刀待机时，左手低托鞘身下段，完整刀柄露在手的上方，右手用原版空手渲染。第一次左键时右手先握柄，再沿鞘抽刀，左手将鞘向反方向稍移后下沉。
- 出鞘后左键依次为袈裟斩（右上到左下）、逆袈裟（左下到右上）、下劈（右侧上段举刀，手与刀一起落过准星）。拔刀斩算作第一段，之后接第二段。停手超过 16 个游戏刻后从第一段重新开始。
- 命中帧之后再次左键会被保留，在当前一刀的衔接帧直接接下一刀，并从前一刀的姿势混合至新动作。四段分别在动作内第 5、5、5、7 个游戏刻（拔刀斩、袈裟斩、逆袈裟、下劈）提交原版近战判定。攻击距离、伤害和受击冷却沿用原版。排队的出刀会根据玩家实际攻速安排开始时机，使下一击命中时冷却条已充满。默认 1.6 攻速下，连续命中至少间隔 13 个游戏刻。
- 刀光取自刀刃外侧四成的轨迹，从命中前 2.1 个游戏刻开始，命中后 4 个游戏刻内淡出。秘源剑为白色，灵源秘剑为翠绿，暗源之剑为血红，两种视角使用同一颜色。
- 出鞘待机时按 `V` 检视，可在按键设置中修改。依次为横刀亮出刀面，左手沿刀背从刀根抹到刀尖，转刃面向自己，然后血振，回到立刀架势。检视中按左键从当时的姿势接攻击。
- 出鞘后空闲 200 个游戏刻（正常速度 10 秒）自动回鞘：左手提鞘迎上，刀尖对准鞘口滑入。回鞘过程中左键会在回鞘后重新拔刀。
- 左手持刀时整套动作左右镜像。本机第一和第三人称共用出刀、连斩、检视与回鞘的计时。第三人称在角色前方播放相同的刀、刀鞘和刀光轨迹，原版玩家手臂维持双手持刀，动作结束后刀柄回到主手掌心。Smooth Player Animations 使用自己的手臂姿势和掌心挂点。
- 第一人称参考「黑伤」联动实录中的三段斩击、收刀和检视分段，使用唐刀自身模型和原创关键帧。

## 动作数据与工具

动作保存在 `assets/sourceofmystery/first_person/tang_dao.json`，游戏在资源重载时读取。关键帧记录刀柄位置、刀身方向、刃口方向、前臂方向，以及副手和刀鞘的通道。收刀待机和伸手时使用拳心偏移。有时间长度的动作按 20 游戏刻/秒、每游戏刻 3 帧写入完整姿态，游戏在相邻样本间插值，由 `TangDaoRig` 解出手臂。

```powershell
python tools/tang_dao/author.py
python tools/tang_dao/report.py
python tools/tang_dao/preview.py draw diagonal rising overhead sheathe inspect
```

`author.py` 保存人工编排的关键姿态并生成每秒 60 个姿态样本。`report.py` 检查两侧手臂顶端是否进入画面、命中时刀身离准星的距离和刃口是否领先。`preview.py` 在 `build/tang-dao-preview/` 生成逐刻示意图。

## 验证

开发客户端验证在模组源码根目录运行，截图保存在 `build/tang-dao-client-check/screenshots/`。

```powershell
.\gradlew.bat runClient -PtangDaoCheck --offline
```

验证新建平坦世界和不动的尸壳，用程序触发原版攻击键和检视键。日志 `TANG_DAO_OK` 记录四次命中的动作顺序和间隔、服务端攻击以及两种主手设置下刀身离准星的最小距离和刃口领先程度。截图包括在同一段拔刀斩中切换两次视角、第三人称继续连斩、回鞘与静态归位，以及五件胸甲的蹲姿和神威天佑的挥刀姿势。独立客户端验证使用 `tools/outsider/run_oculus_smoke.py --tang-dao`，它需要本机存在 `F:/AAAAmc` 实例。加 `--tang-dao-spa` 可在隔离目录加载已安装的 Smooth Player Animations 及其配置。

构建使用 Java 17 和 Forge 1.20.1–47.4.20。秘源剑使用 `models/item/tang_dao*`，灵源秘剑使用 `models/item/spirit_source_dao*`。两个 Blender 导出脚本分别保存在建模工作区的 `modeling/han_ring_pommel_dao/source/` 和 `modeling/tang_dao_emerald/source/`。绿宝石版的导出结果位于 `modeling/tang_dao_emerald/export/minecraft/`。

使用 `python tools/outsider/run_oculus_smoke.py --tang-dao --tang-dao-spirit` 验证灵源秘剑。测试读取游戏内的攻速和基础伤害，在四次命中之间检查满蓄力，并记录第四次命中前目标身上的剩余燃烧时间。

使用 `python tools/outsider/run_oculus_smoke.py --tang-dao --tang-dao-dark` 验证暗源之剑。测试按服务端实际造成伤害的次数检查燃烧与凋零叠加，并检查快捷栏切换触发的扫光及其结束状态。截图覆盖第一和第三人称回鞘、夜间鞘纹、握柄和扫光。

暗源之剑使用血晶唐刀 V2 长穗版。建模工作区的 `modeling/tang_dao_blood_crystal/` 保存源模型 `blender/Blood_Crystal_Tang_Dao_v2.blend` 和脚本 `source/export_minecraft.py`。用 Blender 打开源模型并运行脚本，传入 `-- --split-tassel`，即可从原版 V2 OBJ 分离穗束并将挂点导出到 `export/v2/minecraft-held/`。游戏里挂环随刀柄运动，穗束在挂点下垂。

- [《拔刀剑：重锋》项目页](https://www.curseforge.com/minecraft/mc-mods/slashblade-resharped)
- [《三角洲行动》黑伤官方公众号实录](https://news.17173.com/content/11032026/112957604.shtml)
- [《故宫博物院院刊》太原乱石滩唐代壁画墓发掘简报](https://img.dpm.org.cn/Uploads/File/2023/05/19/u6466de438a7ad.pdf)
