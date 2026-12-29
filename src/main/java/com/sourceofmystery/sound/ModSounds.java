package com.sourceofmystery.sound;

import com.sourceofmystery.SourceOfMystery;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.HashMap;
import java.util.Map;

/**
 * 自制音效与原版采样的事件注册。变体、距离和字幕由 sounds.json 配置。
 */
public final class ModSounds {

    public static final DeferredRegister<SoundEvent> SOUNDS =
            DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, SourceOfMystery.MOD_ID);
    public static final RegistryObject<SoundEvent> BLACK_DESCENT = register("black_dragon.descent");
    public static final RegistryObject<SoundEvent> BLACK_PULSE = register("black_dragon.pulse");
    public static final RegistryObject<SoundEvent> BLACK_STING = register("black_dragon.sting");
    public static final RegistryObject<SoundEvent> BLACK_QUAKE = register("black_dragon.quake");
    public static final RegistryObject<SoundEvent> BLACK_RISE = register("black_dragon.rise");
    public static final RegistryObject<SoundEvent> BLACK_INHALE = register("black_dragon.inhale");
    public static final RegistryObject<SoundEvent> BLACK_HOVER = register("black_dragon.hover");
    public static final RegistryObject<SoundEvent> BLACK_PLUNGE = register("black_dragon.plunge");
    public static final RegistryObject<SoundEvent> BLACK_LANDING = register("black_dragon.landing");
    public static final RegistryObject<SoundEvent> BLACK_DISPERSE = register("black_dragon.disperse");
    public static final RegistryObject<SoundEvent> BLACK_ORBIT = register("black_dragon.orbit");
    public static final RegistryObject<SoundEvent> BLACK_DIVE = register("black_dragon.dive");
    public static final RegistryObject<SoundEvent> BLACK_IMPACT = register("black_dragon.impact");
    public static final RegistryObject<SoundEvent> BLACK_INTRO_ROAR = register("black_dragon.intro_roar");
    public static final RegistryObject<SoundEvent> BLACK_ATTACK_ROAR = register("black_dragon.attack_roar");
    public static final RegistryObject<SoundEvent> BLACK_DRAW = register("black_dragon.draw");
    public static final RegistryObject<SoundEvent> BLACK_BEAM = register("black_dragon.beam");
    public static final RegistryObject<SoundEvent> BLACK_CLAW = register("black_dragon.claw");
    public static final RegistryObject<SoundEvent> BLACK_GROWL = register("black_dragon.growl");
    public static final RegistryObject<SoundEvent> ARCHMAGE_CHARGE=register("archmage.charge");
    public static final RegistryObject<SoundEvent> ARCHMAGE_CHANT=register("archmage.chant");
    public static final RegistryObject<SoundEvent> ARCHMAGE_THUNDER=register("archmage.thunder");
    public static final RegistryObject<SoundEvent> ARCHMAGE_RELEASE=register("archmage.release");
    public static final RegistryObject<SoundEvent> ARCHMAGE_METEOR_FALL=register("archmage.meteor_fall");
    public static final RegistryObject<SoundEvent> ARCHMAGE_RITUAL_WIND=register("archmage.ritual_wind");
    public static final Map<String,RegistryObject<SoundEvent>> ARCHMAGE_VOICES=new HashMap<>();
    static {
        for(String id:com.sourceofmystery.entity.OutsiderVoice.IDS)ARCHMAGE_VOICES.put(id,register("archmage.voice."+id));
    }

    /** 瞬移前的蓄力声 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_TELEPORT_CHARGE = register("dragon_soul.teleport_charge");

    /** 瞬移落地 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_TELEPORT = register("dragon_soul.teleport");

    /** 劈 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_CLEAVE = register("dragon_soul.cleave");

    /** 刺 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_THRUST = register("dragon_soul.thrust");

    /** 砍 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_SLASH = register("dragon_soul.slash");

    /** 近战命中 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_HIT = register("dragon_soul.hit");

    /** 踢 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_KICK = register("dragon_soul.kick");

    /** 抓取俯冲 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_GRAB = register("dragon_soul.grab");

    /** 抬手召唤法阵 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_MAGIC_CHARGE = register("dragon_soul.magic_charge");

    /** 掷枪 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_SPEAR_THROW = register("dragon_soul.spear_throw");

    /** 长枪飞回 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_SPEAR_RETURN = register("dragon_soul.spear_return");

    /** 转枪后摇 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_FLOURISH = register("dragon_soul.flourish");

    /** 振翅 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_WINGS = register("dragon_soul.wings");

    /** 出场：威压 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_OMEN = register("dragon_soul.omen");

    /** 出场：空间裂缝撕裂 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_RIFT = register("dragon_soul.rift");

    /** 出场：龙吟 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_ROAR = register("dragon_soul.roar");

    /** 受伤 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_HURT = register("dragon_soul.hurt");

    /** 神威天道存在期间循环播放的威压音乐 */
    public static final RegistryObject<SoundEvent> DIVINE_HEAVENLY_DAO_AMBIENT = register("divine_heavenly_dao.ambient");

    /** 锤击地面 */
    public static final RegistryObject<SoundEvent> DIVINE_HEAVENLY_DAO_SLAM = register("divine_heavenly_dao.slam");

    /** 技能前摇 */
    public static final RegistryObject<SoundEvent> DIVINE_HEAVENLY_DAO_CHARGE = register("divine_heavenly_dao.charge");

    /** 降临：法阵展开、天雷滚滚 */
    public static final RegistryObject<SoundEvent> DIVINE_HEAVENLY_DAO_DESCEND = register("divine_heavenly_dao.descend");

    /** 大招：凝聚黑色球体 */
    public static final RegistryObject<SoundEvent> DIVINE_HEAVENLY_DAO_ORB_CHARGE = register("divine_heavenly_dao.orb_charge");

    /** 大招：黑色球体爆炸 */
    public static final RegistryObject<SoundEvent> DIVINE_HEAVENLY_DAO_ORB_EXPLODE = register("divine_heavenly_dao.orb_explode");

    /** 龙魂大招：龙魂解放的爆发声 */
    public static final RegistryObject<SoundEvent> DRAGON_SOUL_ULTIMATE = register("dragon_soul.ultimate");

    /** 泣死之主：凋灵躯壳爆开 */
    public static final RegistryObject<SoundEvent> WEEPING_HUSK_BURST = register("weeping_death_lord.husk_burst");

    /** 泣死之主：出场咆哮 */
    public static final RegistryObject<SoundEvent> WEEPING_ROAR = register("weeping_death_lord.roar");

    /** 泣死之主：挥动镰刀 */
    public static final RegistryObject<SoundEvent> WEEPING_SWING = register("weeping_death_lord.swing");

    /** 泣死之主：劈斩砸地、地震 */
    public static final RegistryObject<SoundEvent> WEEPING_QUAKE = register("weeping_death_lord.quake");

    /** 泣死之主：掷出镰刀 */
    public static final RegistryObject<SoundEvent> WEEPING_THROW = register("weeping_death_lord.throw");

    /** 泣死之主：凋灵头发射骷髅 */
    public static final RegistryObject<SoundEvent> WEEPING_SKULL = register("weeping_death_lord.skull");

    /** 泣死之主：吸附蓄力 */
    public static final RegistryObject<SoundEvent> WEEPING_CHARGE = register("weeping_death_lord.charge");

    /** 泣死之主：抓住玩家 */
    public static final RegistryObject<SoundEvent> WEEPING_GRAB = register("weeping_death_lord.grab");

    /** 泣死之主：斩碎空间 */
    public static final RegistryObject<SoundEvent> WEEPING_SHATTER = register("weeping_death_lord.shatter");

    /** 泣死之主：斩碎空间时的晶体碎裂余音 */
    public static final RegistryObject<SoundEvent> WEEPING_SHATTER_RING = register("weeping_death_lord.shatter_ring");

    /** 泣死之主：出场咆哮的低吼层（和 WEEPING_ROAR 叠在一起播放） */
    public static final RegistryObject<SoundEvent> WEEPING_ROAR_BEAST = register("weeping_death_lord.roar_beast");

    /** 泣死之主：笨重镰刀破风的呼啸 */
    public static final RegistryObject<SoundEvent> WEEPING_WHOOSH = register("weeping_death_lord.whoosh");

    /** 泣死之主：沉重的撞击 */
    public static final RegistryObject<SoundEvent> WEEPING_IMPACT = register("weeping_death_lord.impact");

    /** 泣死之主：抓住猎物时的心跳 */
    public static final RegistryObject<SoundEvent> WEEPING_HEARTBEAT = register("weeping_death_lord.heartbeat");

    /** 泣死之主大招：凝聚魔法阵 */
    public static final RegistryObject<SoundEvent> WEEPING_LASER_CHARGE = register("weeping_death_lord.laser_charge");

    /** 泣死之主大招：激光发射的冲击 */
    public static final RegistryObject<SoundEvent> WEEPING_LASER_BOOM = register("weeping_death_lord.laser_boom");

    /** 泣死之主大招：激光持续的嗡鸣 */
    public static final RegistryObject<SoundEvent> WEEPING_LASER = register("weeping_death_lord.laser");

    /**
     * 龙魂日语语音，音源见 assets/sourceofmystery/sounds/voice/dragon_soul/voice.txt。
     * 每条语音都有同名的口型 + 表情动画 boss_voice_&lt;id&gt;，由 DragonSoulBoss.speak 一起触发。
     */
    public static final String[] DRAGON_SOUL_VOICE_IDS = {
            "intro", "engage", "quick", "grab", "punish", "throw", "spear", "magic", "taunt", "pant",
            "half", "ultimate", "kill", "death", "kiai1", "kiai2"
    };
    public static final Map<String, RegistryObject<SoundEvent>> DRAGON_SOUL_VOICES = new HashMap<>();

    static {
        for (String id : DRAGON_SOUL_VOICE_IDS) {
            DRAGON_SOUL_VOICES.put(id, register("dragon_soul.voice." + id));
        }
    }

    public static final RegistryObject<SoundEvent> ARCHMAGE_VOID_WAKE=register("archmage.void_wake");
    public static final RegistryObject<SoundEvent> ARCHMAGE_VOID_BREAK=register("archmage.void_break");
    public static final RegistryObject<SoundEvent> ARCHMAGE_VOID_SEAL=register("archmage.void_seal");
    public static final RegistryObject<SoundEvent> ARCHMAGE_HEEL_STEP=register("archmage.heel_step");
    public static final RegistryObject<SoundEvent> ARCHMAGE_FINGER_SNAP=register("archmage.finger_snap");
    public static final RegistryObject<SoundEvent> BOOST_ON=register("gear.on");
    public static final RegistryObject<SoundEvent> BOOST_OFF=register("gear.off");
    public static final RegistryObject<SoundEvent> SHIELD_HIT=register("gear.shield");
    public static final RegistryObject<SoundEvent> SHIELD_BREAK=register("gear.break");
    public static final RegistryObject<SoundEvent> SHIELD_PROTECT=register("gear.protect");
    private ModSounds() {
    }

    private static RegistryObject<SoundEvent> register(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(new ResourceLocation(SourceOfMystery.MOD_ID, name)));
    }
}
