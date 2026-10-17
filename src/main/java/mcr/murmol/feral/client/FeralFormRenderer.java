package mcr.murmol.feral.client;

import org.joml.Vector3f;

import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.api.distmarker.Dist;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.util.Mth;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.Direction;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import mcr.murmol.feral.FeralForm;
import mcr.murmol.feral.FeralFormManager;
import mcr.murmol.compat.FPMCompat;
import mcr.astralcruse.client.animation.FeralBedrockPlayerAnimator;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 玩家变形渲染调度。
 * 采用原版 MCreator 的 renderHumanoid/renderEntity 渲染逻辑：
 * 自行调用 setupRotations、prepareMobModel、setupAnim（触发 AstralCruse Bedrock 动画 Mixin），
 * 并应用正确的 scale/translate 偏移。
 */
@EventBusSubscriber(Dist.CLIENT)
public class FeralFormRenderer {

	/** 尾巴 idle↔walk 交叉混合时长（tick），与身体动画 TRANSITION_TICKS 一致 */
	private static final float TAIL_BLEND_TICKS = 4.0F;

	/** 尾巴混合状态（每实体，键为弱引用避免泄漏） */
	private static final java.util.WeakHashMap<Player, TailBlend> TAIL_BLENDS = new java.util.WeakHashMap<>();
	/** 石像状态冻结的朝向（按玩家 UUID 记录进入石像那一刻的 身体yaw / 头部相对yaw / 头部俯仰） */
	private static final java.util.Map<java.util.UUID, float[]> STATUE_POSES = new java.util.HashMap<>();

	/**
	 * 石像状态冻结的身体 yaw（供盔甲层把原版渲染空间的实时 yaw 修正回冻结值）；
	 * 非石像或本帧尚未渲染兽身时返回 null。
	 */
	public static Float frozenStatueBodyYaw(java.util.UUID playerId) {
		float[] frozen = STATUE_POSES.get(playerId);
		return frozen == null ? null : frozen[0];
	}


	@SubscribeEvent
	public static void onClientTick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
		net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
		if (mc.player == null || mc.level == null)
			return;
		FeralFormManager.hoverFlightClientTick(mc.player, FeralFormManager.getForm(mc.player));
		// 石化朝向钉死：在全部实体 tick 结束后把身体/头部转角冻结在上一帧值，
		// 渲染插值两端相等即完全静止，消除与客户端视角更新互相打架的抽搐
		for (net.minecraft.world.entity.Entity e : mc.level.entitiesForRendering()) {
			if (e instanceof LivingEntity living
					&& mcr.murmol.potion.PetrifyMobEffect.isPetrified(living)) {
				// FPM 第一人称看自己且为狛犬形态：不钉死朝向，让身体/头跟随视角转动
				if (living instanceof AbstractClientPlayer local
						&& isFirstPersonLocalView(local)
						&& FeralFormManager.getForm(local).hasStatueState()) {
					continue;
				}
				living.yBodyRot = living.yBodyRotO;
				living.yHeadRot = living.yHeadRotO;
			}
		}
	}

	/**
	 * 石化玩家的头部俯仰冻结：原版玩家模型的头部俯仰直接取自 xRot，
	 * 而鼠标移动每帧直接修改 xRot（不经过 tick），无法用 per-tick 钉死。
	 * 渲染前把 xRot 冻结在石化后首次渲染的值，渲染后还原（不影响鼠标视角累积）。
	 */
	private static final java.util.WeakHashMap<Player, Float> PETRIFY_FROZEN_XROT = new java.util.WeakHashMap<>();
	private static final java.util.WeakHashMap<Player, float[]> PETRIFY_XROT_RENDER_BACKUP = new java.util.WeakHashMap<>();

	/** RenderPlayerEvent.Pre 调用：冻结石化玩家的头部俯仰 */
	private static void applyPetrifyRenderFreeze(Player player) {
		// FPM 第一人称看自己且为狛犬形态：不冻结头部俯仰，跟随鼠标视角
		if (player instanceof AbstractClientPlayer local
				&& isFirstPersonLocalPlayer(local)
				&& FeralFormManager.getForm(local).hasStatueState()) {
			PETRIFY_FROZEN_XROT.remove(player);
			return;
		}
		if (!mcr.murmol.potion.PetrifyMobEffect.isPetrified(player)) {
			PETRIFY_FROZEN_XROT.remove(player);
			return;
		}
		Float frozen = PETRIFY_FROZEN_XROT.get(player);
		if (frozen == null) {
			frozen = player.getXRot();
			PETRIFY_FROZEN_XROT.put(player, frozen);
		}
		PETRIFY_XROT_RENDER_BACKUP.put(player, new float[] {player.getXRot(), player.xRotO});
		player.setXRot(frozen);
		player.xRotO = frozen;
	}

	/** RenderPlayerEvent.Post 调用：还原石化玩家的 xRot（保持鼠标视角累积不受影响） */
	private static void restorePetrifyRenderFreeze(Player player) {
		float[] backup = PETRIFY_XROT_RENDER_BACKUP.remove(player);
		if (backup != null) {
			player.setXRot(backup[0]);
			player.xRotO = backup[1];
		}
	}

	/** 文鳐等禁用第一人称手臂的形态：第一人称手臂由项目原有的 onRenderArm（RenderArmEvent）机制处理 */

	/**
	 * 月蛾/文鳐：取消移速降低（如月蛾白天 -0.05、文鳐陆地 -0.085）带来的视野（FOV）缩小效果。
	 * 固定 FOV 修正为 1.0（与原版无移速增减时一致）。
	 */
	@SubscribeEvent
	public static void onComputeFov(net.neoforged.neoforge.client.event.ComputeFovModifierEvent event) {
		FeralForm form = FeralFormManager.getForm(event.getPlayer());
		if (form == mcr.murmol.feral.FeralForms.SILKMOTH
				|| form == mcr.murmol.feral.FeralForms.WENYAO) {
			event.setNewFovModifier(1.0F);
		}
	}

	@SubscribeEvent
	public static void onRenderPlayer(RenderPlayerEvent.Pre event) {
		Player player = event.getEntity();
		// 石化玩家：先冻结头部俯仰（含人类形态等非野性玩家，须在 isFeral 判定之前）
		applyPetrifyRenderFreeze(player);
		FeralForm form = FeralFormManager.getForm(player);
		if (!form.isFeral())
			return;

		// YSM 联动：该玩家正由 YSM 渲染时，本项目不渲染自己的兽形模型
		if (mcr.murmol.compat.YsmCompat.isYsmRendering(player))
			return;

		// 整体替换形态（如文鳐）已由 WenyaoPlayerRenderer 渲染器偷换接管，本事件不再触发
		if (form.getWholeModelLayer() != null)
			return;

		PlayerModel bodyModel = form.getBodyModel();
		if (bodyModel == null)
			// 无自定义身体模型（如 test 形态）：保留原版玩家模型原样渲染，
			// Bedrock 动画由 FeralPlayerModelMixin 在原版 setupAnim 中直接驱动
			return;

		hideVanillaParts(event.getRenderer().getModel());

		ResourceLocation texture = resolveTexture(form, event.getEntity());
		if (texture != null) {
			renderHumanoid(event, form, bodyModel,
					event.getMultiBufferSource().getBuffer(RenderType.armorCutoutNoCull(texture)));
		}
	}

	/** 隐藏原版玩家模型全部部件（整体替换/包装形态共用） */
	private static void hideVanillaParts(PlayerModel model) {
		model.head.visible = false;
		model.hat.visible = false;
		model.body.visible = false;
		model.jacket.visible = false;
		model.leftArm.visible = false;
		model.leftLeg.visible = false;
		model.leftPants.visible = false;
		model.leftSleeve.visible = false;
		model.rightArm.visible = false;
		model.rightLeg.visible = false;
		model.rightPants.visible = false;
		model.rightSleeve.visible = false;
	}

	/** 石像状态贴图：石头 / 磐座上为苔石（专用狛犬石像贴图，与模型 UV 布局一致） */
	private static final ResourceLocation STONE_TEXTURE = ResourceLocation.fromNamespaceAndPath("murmol", "textures/entities/komainu_stone.png");
	private static final ResourceLocation MOSSY_STONE_TEXTURE = ResourceLocation.fromNamespaceAndPath("murmol", "textures/entities/komainu_mossy_stone.png");

	/** 狛犬石像/石化状态改用石头贴图，其余形态返回形态贴图（WenyaoPlayerRenderer 也复用） */
	static ResourceLocation resolveTexture(FeralForm form, net.minecraft.world.entity.LivingEntity entity) {
		if (mcr.murmol.potion.PetrifyMobEffect.isPetrified(entity))
			return STONE_TEXTURE;
		if (form.hasStatueState() && mcr.murmol.feral.FeralFormManager.isInStatue(entity))
			return mcr.murmol.feral.FeralFormManager.isInBanzaStatue(entity) ? MOSSY_STONE_TEXTURE : STONE_TEXTURE;
		return form.getTexture();
	}

	/**
	 * 取消原版 PlayerRenderer.setupRotations 的游泳/爬行前倾旋转。
	 * 在 setupRotations 之后调用：按原版计算公式施加逆旋转/逆平移，
	 * 使所有形态在水中游泳或陆上爬行时模型保持直立。
	 */
	static void cancelSwimRotation(Player entity, PoseStack poseStack, float partialTick) {
		if (entity.isFallFlying())
			return;
		float swimAmount = entity.getSwimAmount(partialTick);
		if (swimAmount <= 0.0F)
			return;
		float targetRot = entity.isInWater() ? -90.0F - entity.getViewXRot(partialTick) : -90.0F;
		float applied = Mth.lerp(swimAmount, 0.0F, targetRot);
		// 先逆平移（原版爬行时的 (0,-1,0.3) 偏移），再逆旋转
		if (entity.isVisuallySwimming()) {
			poseStack.translate(0.0F, 1.0F, -0.3F);
		}
		poseStack.mulPose(Axis.XP.rotationDegrees(-applied));
	}

	@SubscribeEvent
	public static void onRenderArm(RenderArmEvent event) {
		Player player = event.getPlayer();
		FeralForm form = FeralFormManager.getForm(player);
		if (!form.isFeral())
			return;
		// YSM 联动：该玩家正由 YSM 渲染时，本项目不渲染自己的第一人称兽手
		// （同时规避下方把活动渲染器强转为 PlayerRenderer 在 YSM 替换渲染器时崩溃）
		if (mcr.murmol.compat.YsmCompat.isYsmRendering(player))
			return;
		// 按形态属性决定是否显示；手动开关可强制显示形态定义中隐藏的手臂
		if (!form.showFirstPersonArm() && !mcr.murmol.MurmolModConfig.SHOW_HIDDEN_FERAL_ARM.get()) {
			// 不显示形态手臂时，同时隐藏原版玩家第一人称手臂
			event.setCanceled(true);
			return;
		}

		PlayerModel bodyModel = form.getBodyModel();
		if (bodyModel == null)
			return;

		// 复用 resolveTexture：石化/石像状态时第一人称手臂同步换石头贴图
		ResourceLocation texture = resolveTexture(form, player);
		if (texture == null)
			return;

		event.setCanceled(true);

		PlayerModel playerOriginal = (PlayerModel) ((net.minecraft.client.renderer.entity.player.PlayerRenderer) (Object) net.minecraft.client.Minecraft.getInstance()
				.getEntityRenderDispatcher().getRenderer(player)).getModel();
		boolean lefthanded = event.getArm() == HumanoidArm.LEFT;
		ModelPart part = lefthanded ? bodyModel.leftArm : bodyModel.rightArm;
		boolean partVisible = part.visible;
		part.resetPose();
		if (lefthanded)
			playerOriginal.leftArm.resetPose();
		else
			playerOriginal.rightArm.resetPose();
		part.copyFrom(lefthanded ? playerOriginal.leftArm : playerOriginal.rightArm);
		part.visible = true;
		// 隐藏手臂上的物品挂点骨骼（left_item/right_item），避免第一人称出现多余面片
		for (String name : new String[] {"left_item", "right_item"}) {
			ModelPart itemBone = FeralBedrockPlayerAnimator.findBone(part, name);
			if (itemBone != null) {
				itemBone.visible = false;
			}
		}
		part.zRot = 0.1f;
		part.xRot = -0.005f;
		part.y = 2;
		// 第一人称专属手臂动画：右臂 Y 旋转 +45°，左臂 Y 旋转 -45°
		float armYaw = (float) Math.toRadians(45.0);
		if (lefthanded) {
			part.yRot -= armYaw;
		} else {
			part.yRot += armYaw;
		}
		part.render(event.getPoseStack(),
				event.getMultiBufferSource().getBuffer(RenderType.armorCutoutNoCull(texture)),
				event.getPackedLight(), LivingEntityRenderer.getOverlayCoords(player, 0));
		part.visible = partVisible;
	}

	/** 渲染结束后还原骨骼偏移，避免下一帧累积（手臂的 y 不会被 setupAnim 重置） */
	@SubscribeEvent
	public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
		Player player = event.getEntity();
		// 石化玩家渲染结束：还原被冻结的头部俯仰字段
		restorePetrifyRenderFreeze(player);
		FeralForm form = FeralFormManager.getForm(player);
		if (!form.isFeral())
			return;
	}

	private static Map<String, ModelPart> extraBodyParts(FeralForm form) {
		return FeralFormModels.getExtraBodyParts(form.getBodyLayer());
	}

	private static void offsetScale(PlayerModel model, Vector3f offset) {
		model.head.offsetScale(offset);
		model.head.y += offset.x() > 0 ? 0.05 : -0.05;
		model.body.offsetScale(offset);
		model.leftArm.offsetScale(offset);
		model.rightArm.offsetScale(offset);
		model.leftLeg.offsetScale(offset);
		model.rightLeg.offsetScale(offset);
		model.hat.offsetScale(offset);
		model.hat.y += offset.x() > 0 ? 0.05 : -0.05;
		model.jacket.offsetScale(offset);
		model.leftSleeve.offsetScale(offset);
		model.rightSleeve.offsetScale(offset);
		model.leftPants.offsetScale(offset);
		model.rightPants.offsetScale(offset);
	}

	/** 是否处于「第一人称观看本地玩家自身」的视角（不要求 FPM 正在渲染，tick 阶段用）。 */
	public static boolean isFirstPersonLocalView(AbstractClientPlayer entity) {
		Minecraft mc = Minecraft.getInstance();
		return entity == mc.player
				&& mc.options.getCameraType() == CameraType.FIRST_PERSON
				&& entity == mc.getCameraEntity();
	}

	/**
	 * 是否为「FPM 正在第一人称渲染本地玩家自身身体」。
	 * 第三人称看自己 / 其他玩家均不满足；背包界面等 renderEntityInInventory 自绘
	 * 玩家模型路径不满足 FPM 的 isRenderingPlayer() 状态，正常显示头部。
	 */
	public static boolean isFirstPersonLocalPlayer(AbstractClientPlayer entity) {
		return isFirstPersonLocalView(entity) && FPMCompat.isRenderingPlayerFirstPerson();
	}

	/**
	 * 原版 MCreator renderHumanoid 逻辑。
	 * setupAnim 会被 AstralCruse 的 FeralPlayerModelMixin 注入，应用 Bedrock 动画。
	 * 尾巴已整合进躯干模型，此处额外应用尾巴关键帧动画。
	 */
	private static void renderHumanoid(RenderPlayerEvent event, FeralForm form, PlayerModel model, VertexConsumer vertexConsumer) {
		PoseStack poseStack = event.getPoseStack();
		((HumanoidModel) event.getRenderer().getModel()).copyPropertiesTo(model);
		hideItemBones(model);
		AbstractClientPlayer entity = (AbstractClientPlayer) event.getEntity();
		float partialTick = event.getPartialTick();
		model.attackTime = entity.getAttackAnim(partialTick);
		float limbSwing = entity.walkAnimation.position(partialTick);
		float limbSwingAmount = entity.walkAnimation.speed(partialTick);
		// 石像状态冻结关键帧推进（尾部/附加骨骼动画与本模型 setupAnim 后的采样共用此时钟）
		float ageInTicks = FeralBedrockPlayerAnimator.effectiveAge(entity, entity.tickCount + partialTick);
		float interpolatedBodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
		float interpolatedHeadYaw = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot);
		if (entity.isPassenger() && entity.getVehicle() instanceof LivingEntity vehicle) {
			interpolatedBodyYaw = Mth.rotLerp(partialTick, vehicle.yBodyRotO, vehicle.yBodyRot);
			float yawDiff = Mth.wrapDegrees(interpolatedHeadYaw - interpolatedBodyYaw);
			if (yawDiff < -85.0F)
				yawDiff = -85.0F;
			if (yawDiff >= 85.0F)
				yawDiff = 85.0F;
			interpolatedBodyYaw = interpolatedHeadYaw - yawDiff;
			if (yawDiff * yawDiff > 2500.0F) {
				interpolatedBodyYaw += yawDiff * 0.2F;
			}
			interpolatedBodyYaw = Mth.wrapDegrees(interpolatedBodyYaw);
		}
		// 石像状态：身体与头部朝向全部冻结在进入石像那一刻，不跟随视角转动
		float headPitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
		float netHeadYaw;
		boolean fpmFirstPerson = isFirstPersonLocalPlayer(entity);
		if (mcr.murmol.feral.FeralFormManager.isInStatue(entity)) {
			if (fpmFirstPerson) {
				// FPM 第一人称（狛犬石像）：不锁定朝向，身体/头跟随视角转动；保留冻结值供他人第三人称渲染
				netHeadYaw = interpolatedHeadYaw - interpolatedBodyYaw;
			} else {
				float currentBodyYaw = interpolatedBodyYaw;
				float currentNetHeadYaw = interpolatedHeadYaw - currentBodyYaw;
				float currentPitch = headPitch;
				float[] frozen = STATUE_POSES.computeIfAbsent(entity.getUUID(),
						k -> new float[] {currentBodyYaw, currentNetHeadYaw, currentPitch});
				interpolatedBodyYaw = frozen[0];
				netHeadYaw = frozen[1];
				headPitch = frozen[2];
			}
		} else {
			STATUE_POSES.remove(entity.getUUID());
			netHeadYaw = interpolatedHeadYaw - interpolatedBodyYaw;
		}
		poseStack.pushPose();
		model.prepareMobModel(entity, limbSwing, limbSwingAmount, partialTick);
		model.setupAnim(entity, limbSwing, limbSwingAmount, ageInTicks, netHeadYaw, headPitch);
		applyTailAnimation(form, entity, model, limbSwing, limbSwingAmount, ageInTicks);
		applyBipedAnimation(form, entity, limbSwing, limbSwingAmount, ageInTicks);
		// 文鳐：并入标准 body 形态管线后，在此保留鱼形态专属动画（fish_idle/fish_flying/fish_moving_swim/fish_moving_land）
		if (form == mcr.murmol.feral.FeralForms.WENYAO) {
			applyWenyaoAnimation(form, entity, model.body, limbSwingAmount, ageInTicks, partialTick);
		}
		if (entity.hasPose(Pose.SLEEPING)) {
			Direction direction = entity.getBedOrientation();
			if (direction != null) {
				float eyeHeightOffset = entity.getEyeHeight(Pose.STANDING) - 0.1F;
				poseStack.translate((float) (-direction.getStepX()) * eyeHeightOffset, 0.0F,
						(float) (-direction.getStepZ()) * eyeHeightOffset);
			}
		}
		// 与原版 LivingEntityRenderer.render 顺序一致：先施加形态尺寸缩放，再 setupRotations。
		// setupRotations 被 Mixin 替换为 body 根骨骼变换（含 13/-5 基准位移），
		// 该位移必须与原版图层（盔甲层）处于同一缩放空间，否则尺寸形态头盔错位
		float bodyScale = entity.getScale();
		poseStack.scale(bodyScale, bodyScale, bodyScale);
		event.getRenderer().setupRotations(entity, poseStack, ageInTicks, interpolatedBodyYaw, partialTick, 0);
		// Blockbench 包装模型二级翻转（尺寸缩放已在上方施加）
		poseStack.scale(-0.938f, -0.938f, 0.938f);
		poseStack.translate(0.0D, -1.50D, 0.0D);
		Vector3f offset = new Vector3f(0.015f);
		offsetScale(model, offset);
		for (ModelPart part : extraBodyParts(form).values()) {
			part.offsetScale(offset);
		}
		boolean firstPerson = isFirstPersonLocalPlayer(entity);
		// 文鳐鱼形：鱼头在 body 子树内（包装 head 为空部件），第一人称需单独隐藏鱼头骨骼
		ModelPart wenyaoHeadBone = null;
		if (firstPerson) {
			// 第一人称看不到自己的头（相机位于头部位置），隐藏兽身头部
			model.head.visible = false;
			if (form == mcr.murmol.feral.FeralForms.WENYAO) {
				wenyaoHeadBone = FeralBedrockPlayerAnimator.findBone(model.body, "head");
				if (wenyaoHeadBone != null) {
					wenyaoHeadBone.visible = false;
				}
			}
		}
		model.renderToBuffer(poseStack, vertexConsumer, event.getPackedLight(),
				LivingEntityRenderer.getOverlayCoords(entity, 0));
		// biped_* 附加骨骼额外渲染（不在包装模型内，与身体同变换、同纹理）
		for (ModelPart part : extraBodyParts(form).values()) {
			part.render(poseStack, vertexConsumer, event.getPackedLight(),
					LivingEntityRenderer.getOverlayCoords(entity, 0), -1);
		}
		if (firstPerson) {
			model.head.visible = true; // 恢复共享模型，避免影响第三人称
			if (wenyaoHeadBone != null) {
				wenyaoHeadBone.visible = true;
			}
		}
		offset.negate();
		offsetScale(model, offset);
		for (ModelPart part : extraBodyParts(form).values()) {
			part.offsetScale(offset);
		}
		poseStack.popPose();
	}

	/**
	 * 隐藏 left_item / right_item 骨骼组：它们仅作为手持物品的变换挂点
	 * （见 FeralBedrockPlayerAnimator.applyItemTransform），自身是 0 宽度盒子，
	 * 参与渲染会出现多余面片，故整体设为不可见（变换定位不受 visible 影响）。
	 */
	private static void hideItemBones(PlayerModel model) {
		for (ModelPart arm : new ModelPart[] {model.leftArm, model.rightArm}) {
			for (String name : new String[] {"left_item", "right_item"}) {
				ModelPart part = FeralBedrockPlayerAnimator.findBone(arm, name);
				if (part != null) {
					part.visible = false;
				}
			}
		}
	}

	/**
	 * 尾巴已整合进躯干模型。尾部动画取自形态专属动画文件的 tail_idle / tail_walk，
	 * 在 Bedrock 身体动画之后，对涉及的尾巴骨骼（按动画定义查找，如 TailPrimary/bep1）应用采样旋转。
	 * 先重置尾巴部件到默认姿态，再交叉混合：待机与行走按 4 tick 渐进权重过渡（idle×(1-w) + walk×w），
	 * 避免起步/停步时姿态硬切。
	 */
	private static void applyTailAnimation(FeralForm form, Player entity, PlayerModel model, float limbSwing,
			float limbSwingAmount, float ageInTicks) {
		FeralBedrockPlayerAnimator.BedrockAnimation idle = FeralBedrockPlayerAnimator.animationOf(form, "tail_idle");
		FeralBedrockPlayerAnimator.BedrockAnimation walk = FeralBedrockPlayerAnimator.animationOf(form, "tail_walk");
		if (idle == null && walk == null)
			return;

		// 按动画定义的骨骼名在躯干子树中查找尾巴部件
		Set<String> boneNames = new HashSet<>();
		if (idle != null) {
			boneNames.addAll(FeralBedrockPlayerAnimator.boneNames(idle));
		}
		if (walk != null) {
			boneNames.addAll(FeralBedrockPlayerAnimator.boneNames(walk));
		}
		Map<String, ModelPart> parts = new HashMap<>();
		for (String boneName : boneNames) {
			ModelPart part = FeralBedrockPlayerAnimator.findBone(model.body, boneName);
			if (part != null) {
				parts.put(boneName, part);
			}
		}
		if (parts.isEmpty())
			return;

		// 重置尾巴部件及其子部件到默认姿态，避免上一帧动画残留
		parts.values().forEach(part -> part.getAllParts().forEach(ModelPart::resetPose));

		// 行走/待机目标状态切换时记录起点，4 tick 渐进过渡（与身体动画 TRANSITION_TICKS 一致）
		boolean targetWalking = limbSwingAmount > 0.01F;
		TailBlend blend = TAIL_BLENDS.computeIfAbsent(entity, ignored -> new TailBlend());
		if (blend.walking != targetWalking) {
			blend.walking = targetWalking;
			blend.blendStartAge = ageInTicks;
		}
		// 行走相位仅在行走时推进；淡出期间冻结，避免停止后尾巴继续迈步
		float walkPhase = limbSwing * 0.03331F;
		if (targetWalking) {
			blend.walkPhase = walkPhase;
		}
		float progress = Mth.clamp((ageInTicks - blend.blendStartAge) / TAIL_BLEND_TICKS, 0.0F, 1.0F);
		float walkWeight = blend.walking ? progress : 1.0F - progress;

		float idleTime = FeralBedrockPlayerAnimator.animationTime(idle, ageInTicks / 20.0F);
		// 原版 animateWalk 相位：limbSwing * 0.6662 * 50 毫秒，换算为秒 = *0.03331
		float walkTime = FeralBedrockPlayerAnimator.animationTime(walk, blend.walkPhase);
		for (String boneName : boneNames) {
			ModelPart part = parts.get(boneName);
			if (part == null) {
				continue;
			}
			float x = 0.0F;
			float y = 0.0F;
			float z = 0.0F;
			if (idle != null && walkWeight < 1.0F) {
				float[] rotation = FeralBedrockPlayerAnimator.sampleExtraRotation(idle, boneName, idleTime);
				if (rotation != null) {
					x += rotation[0] * (1.0F - walkWeight);
					y += rotation[1] * (1.0F - walkWeight);
					z += rotation[2] * (1.0F - walkWeight);
				}
			}
			if (walk != null && walkWeight > 0.0F) {
				float[] rotation = FeralBedrockPlayerAnimator.sampleExtraRotation(walk, boneName, walkTime);
				if (rotation != null) {
					x += rotation[0] * limbSwingAmount * walkWeight;
					y += rotation[1] * limbSwingAmount * walkWeight;
					z += rotation[2] * limbSwingAmount * walkWeight;
				}
			}
			part.xRot += (float) Math.toRadians(x);
			part.yRot += (float) Math.toRadians(y);
			part.zRot += (float) Math.toRadians(z);
		}
	}

	/** 尾巴交叉混合状态（每实体） */
	private static final class TailBlend {
		boolean walking;
		float blendStartAge = Float.NEGATIVE_INFINITY;
		/** 最近一次行走时的行走相位（淡出期间冻结用） */
		float walkPhase;
	}

	/**
	 * biped_* 附加骨骼动画：每帧还原到烘焙姿态后，按 moth_walk 的对应通道 × limbSwingAmount 叠加摆动。
	 * 与尾巴共用同一实体行走状态（含冻结相位），停步后不会多摆。
	 */
	private static void applyBipedAnimation(FeralForm form, Player entity, float limbSwing,
			float limbSwingAmount, float ageInTicks) {
		Map<String, ModelPart> extras = extraBodyParts(form);
		if (extras.isEmpty())
			return;
		FeralBedrockPlayerAnimator.BedrockAnimation legWalk = FeralBedrockPlayerAnimator.animationOf(form, "moth_walk");
		if (legWalk == null)
			return;

		boolean targetWalking = limbSwingAmount > 0.01F;
		TailBlend blend = TAIL_BLENDS.computeIfAbsent(entity, ignored -> new TailBlend());
		if (blend.walking != targetWalking) {
			blend.walking = targetWalking;
			blend.blendStartAge = ageInTicks;
		}
		if (targetWalking) {
			blend.walkPhase = limbSwing * 0.03331F;
		}
		float walkTime = FeralBedrockPlayerAnimator.animationTime(legWalk, blend.walkPhase);
		for (Map.Entry<String, ModelPart> entry : extras.entrySet()) {
			ModelPart part = entry.getValue();
			part.getAllParts().forEach(ModelPart::resetPose);
			if (!targetWalking) {
				continue;
			}
			float[] rotation = FeralBedrockPlayerAnimator.sampleExtraRotation(legWalk, entry.getKey(), walkTime);
			if (rotation != null) {
				part.xRot += (float) Math.toRadians(rotation[0] * limbSwingAmount);
				part.yRot += (float) Math.toRadians(rotation[1] * limbSwingAmount);
				part.zRot += (float) Math.toRadians(rotation[2] * limbSwingAmount);
			}
		}
	}

	/** 整体替换动画（文鳐）的 idle↔活动 交叉混合时长（tick），与尾巴混合一致 */
	private static final float FISH_BLEND_TICKS = 4.0F;

	/** 整体替换动画的混合状态（每实体） */
	private static final java.util.WeakHashMap<Player, FishBlend> FISH_BLENDS = new java.util.WeakHashMap<>();

	/**
	 * 整体替换模型渲染（如文鳐纯鱼形）：沿用原版 MCreator 的变换管线
	 * （setupRotations + 缩放 + 平移），渲染独立根骨骼并驱动 Bedrock 动画。
	 * 动画状态：按住空格/滞空 → fish_flying（叠加 fish_idle 摆尾）；
	 * 水中游动 → fish_moving_swim；陆上挪动 → fish_moving_land；其余 → fish_idle。
	 * idle 与活动动画按 4 tick 渐进交叉混合。
	 */
	/**
	 * 文鳐动画：全部骨骼还原烘焙姿态后，以 fish_idle 为基底，
	 * 活动动画（fish_flying/fish_moving_swim/fish_moving_land）按权重交叉覆盖；
	 * 全部动画按实体时钟循环采样（地移不用行走相位驱动，避免慢速下动画被拉慢至不可见），
	 * idle 与活动动画按 4 tick 渐进交叉混合；
	 * 切换瞬间前一个动画的推进立即冻结，在其冻结帧上淡入新动画。
	 * 由 WenyaoPlayerRenderer 渲染器偷换后调用。
	 */
	static void applyWenyaoAnimation(FeralForm form, Player entity, net.minecraft.client.model.geom.ModelPart root,
			float limbSwingAmount, float ageInTicks, float partialTick) {
		root.getAllParts().forEach(ModelPart::resetPose);
		// 物品挂点骨骼仅作变换挂点，自身不渲染
		for (String name : new String[] {"left_item", "right_item"}) {
			ModelPart itemBone = FeralBedrockPlayerAnimator.findBone(root, name);
			if (itemBone != null) {
				itemBone.visible = false;
			}
		}
		// 头部跟随视角（动画文件无 head 通道，保持原版视角跟随）
		ModelPart head = FeralBedrockPlayerAnimator.findBone(root, "head");
		if (head != null) {
			float netHeadYaw = Mth.rotLerp(partialTick, entity.yHeadRotO, entity.yHeadRot)
					- Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
			float headPitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
			// 头部俯仰限制在 ±45°，避免鱼头翻转过度
			head.xRot += (float) Math.toRadians(Mth.clamp(headPitch, -45.0F, 45.0F));
			head.yRot += (float) Math.toRadians(Mth.wrapDegrees(netHeadYaw));
		}

		FeralBedrockPlayerAnimator.BedrockAnimation idle = FeralBedrockPlayerAnimator.animationOf(form, "fish_idle");
		// 悬停飞行：滞空或按住空格即视为飞行（同月蛾，含贴地起飞瞬间）
		boolean flying = !entity.onGround()
				|| (entity == net.minecraft.client.Minecraft.getInstance().player
						&& net.minecraft.client.Minecraft.getInstance().options.keyJump.isDown());
		// 移动判定放宽：文鳐陆地移速极慢（属性 -0.085），limbSwingAmount 可能长期低于常规阈值，
		// 叠加水平速度兜底判定，保证陆上挪动能切到 fish_moving_land
		boolean moving = limbSwingAmount > 0.004F
				|| entity.getDeltaMovement().horizontalDistanceSqr() > 1.0E-4D;
		FeralBedrockPlayerAnimator.BedrockAnimation active = null;
		if (flying) {
			active = FeralBedrockPlayerAnimator.animationOf(form, "fish_flying");
		} else if (moving) {
			active = FeralBedrockPlayerAnimator.animationOf(form,
					entity.isInWater() ? "fish_moving_swim" : "fish_moving_land");
		}
		if (idle == null && active == null)
			return;

		FishBlend blend = FISH_BLENDS.computeIfAbsent(entity, ignored -> new FishBlend());
		float dt = blend.lastAge == Float.NEGATIVE_INFINITY ? 0.0F : Mth.clamp(ageInTicks - blend.lastAge, 0.0F, 4.0F);
		blend.lastAge = ageInTicks;
		// 切换条件达成：立即冻结前一个动画的采样时间并开始向新动画过渡
		if (active != null) {
			if (active != blend.active) {
				blend.previous = blend.active;
				blend.active = active;
				blend.weight = 0.0F;
				blend.previousTime = blend.previous == null ? 0.0F
						: FeralBedrockPlayerAnimator.animationTime(blend.previous, ageInTicks / 20.0F);
			}
		} else if (blend.active != null) {
			// 停止活动：冻结旧活动动画并淡出回 idle
			blend.previous = blend.active;
			blend.active = null;
			blend.previousTime = FeralBedrockPlayerAnimator.animationTime(blend.previous, ageInTicks / 20.0F);
		}
		if (blend.active != null) {
			blend.weight = Math.min(blend.weight + dt / FISH_BLEND_TICKS, 1.0F);
		} else {
			blend.weight = Math.max(blend.weight - dt / FISH_BLEND_TICKS, 0.0F);
		}
		if (blend.weight >= 1.0F || blend.weight <= 0.0F) {
			blend.previous = blend.active != null ? blend.previous : null;
		}

		// 采样时间：全部按实体时钟循环取模。
		// 注意：地移动画不用 limbSwing 行走相位驱动——文鳐陆地移速仅约正常的 15%，
		// 相位会被拉慢约 7 倍导致动画近乎静止；按时间播放可保证完整循环，停止后随淡出静止
		float idleTime = idle == null ? 0.0F : FeralBedrockPlayerAnimator.animationTime(idle, ageInTicks / 20.0F);
		float activeTime = blend.active == null ? 0.0F
				: FeralBedrockPlayerAnimator.animationTime(blend.active, ageInTicks / 20.0F);
		float previousTime = blend.previous == null ? 0.0F : blend.previousTime;

		// 汇总全部动画涉及的骨骼，逐骨骼交叉混合
		java.util.Set<String> boneNames = new HashSet<>();
		if (idle != null)
			boneNames.addAll(FeralBedrockPlayerAnimator.boneNames(idle));
		if (blend.active != null)
			boneNames.addAll(FeralBedrockPlayerAnimator.boneNames(blend.active));
		if (blend.previous != null)
			boneNames.addAll(FeralBedrockPlayerAnimator.boneNames(blend.previous));
		for (String boneName : boneNames) {
			ModelPart part = FeralBedrockPlayerAnimator.findBone(root, boneName);
			if (part == null)
				continue;
			float[] out = rotationOf(idle, boneName, idleTime);
			float[] in = rotationOf(blend.active, boneName, activeTime);
			float[] prev = rotationOf(blend.previous, boneName, previousTime);
			// 基准值：无 previous 时为 idle，有 previous 时从 previous 淡入当前目标
			float[] base = prev != null ? prev : out;
			if (base != null) {
				part.xRot += (float) Math.toRadians(base[0]);
				part.yRot += (float) Math.toRadians(base[1]);
				part.zRot += (float) Math.toRadians(base[2]);
			}
			float[] target = blend.active != null ? in : out;
			if (target != null) {
				float w = blend.weight;
				// 摆幅恒定：文鳐陆地移速极慢，若按 limbSwingAmount 缩放动画会近乎不可见
				part.xRot += (float) Math.toRadians((target[0] - (base == null ? 0.0F : base[0])) * w);
				part.yRot += (float) Math.toRadians((target[1] - (base == null ? 0.0F : base[1])) * w);
				part.zRot += (float) Math.toRadians((target[2] - (base == null ? 0.0F : base[2])) * w);
			}
			// 位移通道（fish_moving_land 身体起伏）
			float[] outPos = positionOf(idle, boneName, idleTime);
			float[] inPos = positionOf(blend.active, boneName, activeTime);
			float[] prevPos = positionOf(blend.previous, boneName, previousTime);
			float[] basePos = prevPos != null ? prevPos : outPos;
			float[] targetPos = blend.active != null ? inPos : outPos;
			if (basePos == null && targetPos == null)
				continue;
			float w = blend.weight;
			float bx = basePos == null ? 0.0F : basePos[0];
			float by = basePos == null ? 0.0F : basePos[1];
			float bz = basePos == null ? 0.0F : basePos[2];
			float tx = targetPos == null ? 0.0F : targetPos[0];
			float ty = targetPos == null ? 0.0F : targetPos[1];
			float tz = targetPos == null ? 0.0F : targetPos[2];
			// Bedrock 位移 Y 轴向上，模型坐标 Y 轴向下
			part.x += (tx - bx) * w;
			part.y -= (ty - by) * w;
			part.z += (tz - bz) * w;
		}
	}

	/** 采样动画骨骼旋转（度），动画或骨骼缺失返回 null */
	private static float[] rotationOf(FeralBedrockPlayerAnimator.BedrockAnimation animation, String boneName, float time) {
		return animation == null ? null : FeralBedrockPlayerAnimator.sampleExtraRotation(animation, boneName, time);
	}

	/** 采样动画骨骼位移（模型单位），动画或骨骼缺失返回 null */
	private static float[] positionOf(FeralBedrockPlayerAnimator.BedrockAnimation animation, String boneName, float time) {
		return animation == null ? null : FeralBedrockPlayerAnimator.sampleExtraPosition(animation, boneName, time);
	}

	/** 整体替换动画的混合状态（每实体）；previousTime 为前一个动画被冻结时的采样点 */
	private static final class FishBlend {
		FeralBedrockPlayerAnimator.BedrockAnimation active;
		FeralBedrockPlayerAnimator.BedrockAnimation previous;
		float weight;
		float previousTime;
		float lastAge = Float.NEGATIVE_INFINITY;
	}
}
