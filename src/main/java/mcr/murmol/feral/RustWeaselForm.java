package mcr.murmol.feral;

import java.util.List;
import java.util.Map;

import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import mcr.murmol.init.MurmolModItems;

/**
 * 蚀铁狌形态（Rust Weasel）。
 * 外表由铜块质感构成的长尾狌兽，宛如行走的避雷针：
 * - 附近闪电会被引向自身（避雷针），且雷击伤害免疫、反而少量回血（吃铜锭回血）；
 * - 手持铜锭右键食用回血。
 * 动画采用通用动画（全局 feral_anim.json），不设专属动画文件。
 * 祭品：铜锭 + 铜块 + 粗铜 + 避雷针。
 */
public class RustWeaselForm extends FeralForm {

	public static final String ID = "rust_weasel";

	public RustWeaselForm() {
		super(ID,
				ResourceLocation.fromNamespaceAndPath("murmol", "textures/entities/rust_weasel.png"),
				null,
				ResourceLocation.fromNamespaceAndPath("murmol", "rust_weasel"),
				null,
				() -> mcr.murmol.item.FormSoulItem.forForm("rust_weasel"),
				ResourceLocation.fromNamespaceAndPath("murmol", "get_rust_weasel"),
				Map.of(
						Attributes.MAX_HEALTH, new AttributeModifier(ResourceLocation.fromNamespaceAndPath("murmol", "tf"), 8, AttributeModifier.Operation.ADD_VALUE),
						Attributes.ARMOR, new AttributeModifier(ResourceLocation.fromNamespaceAndPath("murmol", "tf"), 6, AttributeModifier.Operation.ADD_VALUE),
						Attributes.ARMOR_TOUGHNESS, new AttributeModifier(ResourceLocation.fromNamespaceAndPath("murmol", "tf"), 2, AttributeModifier.Operation.ADD_VALUE),
						Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(ResourceLocation.fromNamespaceAndPath("murmol", "tf"), 0.5, AttributeModifier.Operation.ADD_VALUE),
						Attributes.ATTACK_KNOCKBACK, new AttributeModifier(ResourceLocation.fromNamespaceAndPath("murmol", "tf"), 0.5, AttributeModifier.Operation.ADD_VALUE),
						Attributes.MOVEMENT_SPEED, new AttributeModifier(ResourceLocation.fromNamespaceAndPath("murmol", "tf"), -0.02, AttributeModifier.Operation.ADD_VALUE)),
				List.of(
						new ItemStack(Items.COPPER_INGOT),
						new ItemStack(Items.COPPER_BLOCK),
						new ItemStack(Items.RAW_COPPER),
						new ItemStack(Items.LIGHTNING_ROD)));
		// 野性兽形：不显示第一人称手臂
		enableFirstPersonArm();
		// 全身铜质、较为笨重：碰撞箱高度保持默认，宽度野性默认扩展即可
		// 动画采用通用动画：不调用 setAnimationFile（走全局 feral_anim.json），核心骨骼由通用动画驱动
	}
}
