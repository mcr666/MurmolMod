package mcr.murmol;

import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * 客户端配置。在 mod 构造函数中注册为 CLIENT 配置。
 */
public class MurmolModConfig {

	/** 客户端分组 */
	public static final ModConfigSpec.BooleanValue MODIFY_TITLE_SCREEN;
	/** 手动开关：强制显示在形态定义中被隐藏的第一人称形态手臂（默认关闭） */
	public static final ModConfigSpec.BooleanValue SHOW_HIDDEN_FERAL_ARM;
	/** 是否渲染本 mod 生物群系的环境粒子（星界侵蚀群系的 astral_effect，默认开启） */
	public static final ModConfigSpec.BooleanValue RENDER_BIOME_PARTICLES;
	/** 麻雀观战者视角：把四家手牌全部平摊面朝上显示（默认关闭，观战时手牌立放） */
	public static final ModConfigSpec.BooleanValue SPECTATOR_OPEN_HANDS;
	/** 麻雀对局 AI 形象姿态：true=站立（默认站立动画），false=骑乘坐姿（现有潜行动作，默认） */
	public static final ModConfigSpec.BooleanValue MAHJONG_AVATAR_STANDING;
	/** 麻雀观战是否显示牌局内容：true=桌心 8 格内观战者也会被打开和牌/结算界面并收到牌局聊天（默认开），false=观战者仅旁观 */
	public static final ModConfigSpec.BooleanValue SPECTATOR_SHOW_TABLE;
	/** 兽形变形时手持物品位置：true=全部统一叼在嘴部，false=按类别（非工具叼嘴、工具绑手臂，默认） */
	public static final ModConfigSpec.BooleanValue FERAL_ITEMS_ALL_IN_MOUTH;

	public static final ModConfigSpec SPEC;

	static {
		ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
		builder.push("client");
		MODIFY_TITLE_SCREEN = builder
				.comment("Whether the mod should modify the title screen (panorama background, button style and main menu music). Default: false")
				.define("modifyTitleScreen", false);
		SHOW_HIDDEN_FERAL_ARM = builder
				.comment("Manual switch: force-render the first-person feral arm that the form definition hides. Default: false")
				.define("showHiddenFeralArm", false);
		RENDER_BIOME_PARTICLES = builder
				.comment("Whether the mod's biome ambient particles (astral_effect in the astral infection biome) should render. Default: true")
				.define("renderBiomeParticles", true);
		SPECTATOR_OPEN_HANDS = builder
				.comment("Mahjong spectator view: display all four players' hands face-up (flat). Default: false")
				.define("spectatorOpenHands", false);
		MAHJONG_AVATAR_STANDING = builder
				.comment("Mahjong AI avatar pose: true = standing (default standing animation), false = riding crouch pose. Default: false")
				.define("mahjongAvatarStanding", false);
		SPECTATOR_SHOW_TABLE = builder
				.comment("Mahjong spectator shows table content: when true, spectators within 8 blocks of the table are also shown the win/settlement screens and table chat. Default: true")
				.define("spectatorShowTable", true);
		FERAL_ITEMS_ALL_IN_MOUTH = builder
				.comment("Feral form held-item rendering: true = all held items rendered in the mouth, false = by category (non-tools in mouth, tools bound to arms). Default: false")
				.define("feralItemsAllInMouth", false);
		builder.pop();
		SPEC = builder.build();
	}
}
