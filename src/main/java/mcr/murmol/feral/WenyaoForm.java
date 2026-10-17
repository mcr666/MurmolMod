package mcr.murmol.feral;

import java.util.List;

import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.resources.ResourceLocation;

import mcr.murmol.init.MurmolModItems;

/**
 * 文鳐形态（Wenyao）。
 * 特性：悬停飞行（同月蛾）；只能在水中呼吸（陆地上会逐渐缺氧窒息）；
 * 陆地行走极慢，水中游泳迅捷。
 * 渲染：与其他形态相同（bakeBodyModel → PlayerModel 包装 → FeralFormRenderer 渲染），
 * 纯鱼形模型 + 专属 Bedrock 动画（fish_idle/fish_moving_land/fish_moving_swim/fish_flying）。
 */
public class WenyaoForm extends FeralForm {

	public static final String ID = "wen_yao";

	public WenyaoForm() {
		super(ID,
				ResourceLocation.fromNamespaceAndPath("murmol", "textures/entities/wen_yao.png"),
				null,
				ResourceLocation.fromNamespaceAndPath("murmol", "wen_yao"),
				null,
				() -> mcr.murmol.item.FormSoulItem.forForm("wen_yao"),
				ResourceLocation.fromNamespaceAndPath("murmol", "get_wenyao"),
				null,
				List.of(
						new ItemStack(Items.PHANTOM_MEMBRANE),
						new ItemStack(Items.SEAGRASS),
						new ItemStack(Items.WATER_BUCKET)));
		// 祭品中的"任意鱼"按 minecraft:fishes 标签匹配
		setTagMaterial(ItemTags.FISHES);
		// 悬停飞行：长按跳跃键缓慢上升，松手自然下落（同月蛾）
		enableHoverFlight();
		// 无人类手臂模型：第一人称隐藏手臂；第三人称手持物品与盔甲层整体隐藏（见 FeralWholeModelLayersMixin）
		enableFirstPersonArm();
		// 碰撞箱高度固定 0.5 格（视角/眼高随尺寸自动降低），宽度保持野性形态默认扩展
		setHitboxHeight(0.5F);
		// 姿态烘焙定稿的纯鱼形：核心骨骼不驱动，鱼形态专属动画由标准管线内的钩子应用
		setAnimateCoreBones(false);
		// 鱼形 body 烘焙 pivot 为 (0,24,-6)，非人形 (0,12,0) 系；标准管线 applyBodyRenderTransform
		// 会对烘焙姿态施加 -13 模型像素基准位移（baseY=-13-bodyYOffset），令鱼沉地约 0.76 格。
		// 将 bodyYOffset 取 -13 使 baseY 归零，让鱼回到原整模渲染时的地面位置。
		setBodyYOffset(-13.0F);
		setAnimationFile(ResourceLocation.fromNamespaceAndPath("murmol", "player_animations/wen_yao_anim.json"));
	}
}
