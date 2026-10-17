package mcr.astralcruse.client.animation;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import mcr.murmol.feral.FeralForm;
import mcr.murmol.feral.FeralFormManager;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.phys.Vec3;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;

public final class FeralBedrockPlayerAnimator {
	private static final ResourceLocation ANIMATION_FILE = ResourceLocation.fromNamespaceAndPath("astral_cruse", "player_animations/feral_anim.json");
	private static final String[] PLAYER_BONES = {"torso", "head", "right_arm", "left_arm", "right_leg", "left_leg"};
	private static final double HORIZONTAL_MOVE_THRESHOLD_SQR = 0.0004D;
	private static final float LOOP_TIME_DIVISOR = 20.0F;
	private static final float TRANSITION_TICKS = 4.0F;
	private static final float ONE_SHOT_TRANSITION_TICKS = 2.0F;
	private static final float FERAL_ENTRY_TRANSITION_TICKS = 20.0F;
	/** 保留原版 PlayerModel 形态（test）body 根骨骼 Y 基准（原 AstralCruse 校准值） */
	private static final float VANILLA_BODY_Y_OFFSET = 1.0F;
	/** Blockbench 包装模型形态旧骨骼烘焙位移（模型像素）：Y 向下 13（月蛾再叠加 bodyYOffset）、Z 向前 5 */
	private static final float WRAPPED_MODEL_BAKE_Y = 13.0F;
	private static final float WRAPPED_MODEL_BAKE_Z = -5.0F;
	/** 包装模型二级缩放系数（与 renderHumanoid 的 scale(-0.938) 一致）：基准位移须乘此系数 */
	private static final float WRAPPED_MODEL_SPACE_SCALE = 0.938F;
	/** 潜行时 body 根骨骼上移量（模型像素，Y 轴向上空间正值=上移，复刻原版 setupRotations 的 0.125） */
	private static final float CROUCH_RENDER_Y_DELTA = 2.0F;
	private static final Map<LivingEntity, AnimationTransition> TRANSITIONS = new WeakHashMap<>();
	private static final Map<LivingEntity, AnimationPlaybackClock> PLAYBACK_CLOCKS = new WeakHashMap<>();
	private static final Map<LivingEntity, FeralActivation> ACTIVATIONS = new WeakHashMap<>();
	private static final Map<LivingEntity, AnimationTickSelection> TICK_SELECTIONS = new WeakHashMap<>();
	/** 石像状态（狛犬）下的冻结时钟：进入石像时记录当时的 age，之后最多再推进 TRANSITION_TICKS tick（让潜行过渡播完） */
	private static final Map<LivingEntity, Float> STATUE_FROZEN_AGES = new WeakHashMap<>();
	private static final Map<ResourceLocation, Map<String, BedrockAnimation>> ANIMATION_FILES = new HashMap<>();
	private static Map<String, BedrockAnimation> animations;

	private static Map<String, BedrockAnimation> animationsFor(LivingEntity entity) {
		ResourceLocation file = FeralFormManager.getForm(entity).getAnimationFile();
		if (file == null) {
			return animations();
		}
		return animationsForFile(file);
	}

	private FeralBedrockPlayerAnimator() {
	}

	public static void apply(PlayerModel<?> model, LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
		if (!isFeral(entity)) {
			return;
		}
		// 石像状态冻结关键帧推进
		ageInTicks = effectiveAge(entity, ageInTicks);
		Map<String, BedrockAnimation> loadedAnimations = animationsFor(entity);
		// 姿态烘焙定稿的形态（如月蛾）：还原烘焙姿态后仅叠加附加动画（翅膀/腿），尾部由 applyTailAnimation 处理
		if (!FeralFormManager.getForm(entity).animateCoreBones()) {
			applyBakedPoseExtras(entity, model, limbSwing, limbSwingAmount, ageInTicks);
			copyOuterParts(model);
			return;
		}
		SelectedAnimation selectedAnimation = selectAnimation(loadedAnimations, entity, limbSwing, limbSwingAmount, ageInTicks);
		if (selectedAnimation == null) {
			return;
		}
		AnimationTransition transition = transitionFor(entity, selectedAnimation, ageInTicks);
		PlayerPose vanillaPose = PlayerPose.capture(model);
		resetPlayerParts(model);
		float time = selectedAnimation.animation.time(selectedAnimation.seconds);
		boolean animatedHeadRotation = false;
		for (String boneName : PLAYER_BONES) {
			ModelPart part = partFor(model, boneName);
			float[] rotation = blendedRotation(transition, boneName, time, headPitch, netHeadYaw, ageInTicks);
			if (rotation != null) {
				if ("head".equals(boneName)) {
					// 动画自身已含 head 旋转通道（如月蛾 -90+query.head_x_rotation，视角跟随已在表达式内），
					// 直接采用，跳过 applyHeadLook 以免视角叠加；无 head 通道的形态维持原版视角跟随
					animatedHeadRotation = true;
				}
				part.xRot = degreesToRadians(rotation[0]);
				part.yRot = degreesToRadians(rotation[1]);
				part.zRot = degreesToRadians(rotation[2]);
			}
			float[] position = blendedPosition(transition, boneName, time, headPitch, netHeadYaw, ageInTicks);
			if (position != null) {
				applyPosition(part, position);
			}
		}
		if (!animatedHeadRotation) {
			applyHeadLook(model, headPitch, netHeadYaw);
		}
		// 采样动画中六大骨骼之外的附加骨骼（如蚕蛾翅膀），仅自定义模型有这些子骨骼
		applyExtraBones(model, transition.animation, time, headPitch, netHeadYaw);
		// 翅膀附加动画（wings_idle/wings_flying）不在 feral_* 核心动画内，按飞行状态单独采样（如狰）
		applyWingsAnimation(entity, model, limbSwingAmount, ageInTicks);
		float entryAlpha = feralEntryAlpha(entity, ageInTicks);
		if (entryAlpha < 1.0F) {
			vanillaPose.blendInto(model, entryAlpha);
		}
		copyOuterParts(model);
	}

	/**
	 * 是否处于飞行状态：FLY/ELYTRA_FLY 动画态，或悬停飞行形态（如月蛾/狰）本地玩家按住跳跃键
	 * （含贴地起飞瞬间，onGround 仍为 true 的阶段）。
	 */
	private static boolean isFlyingState(LivingEntity entity, float limbSwingAmount) {
		AnimationState state = animationStateForTick(entity, limbSwingAmount);
		if (state == AnimationState.FLY || state == AnimationState.ELYTRA_FLY) {
			return true;
		}
		// 鞘翅规则模式：未真正进入滑翔（isFallFlying→ELYTRA_FLY）前，按住跳跃不算飞行，
		// 避免起跳瞬间就播 wings_flying；悬停模式维持按住空格即飞行
		if (FeralFormManager.useElytraFlight(entity)) {
			return false;
		}
		return FeralFormManager.getForm(entity).canHoverFlight()
				&& entity == net.minecraft.client.Minecraft.getInstance().player
				&& net.minecraft.client.Minecraft.getInstance().options.keyJump.isDown();
	}

	/**
	 * 核心骨骼驱动形态（如狰）的翅膀附加动画：飞行用 wings_flying、其余用 wings_idle。
	 * feral_* 核心动画不含翅膀关键帧，需在身体动画之后按飞行状态单独采样播放；
	 * 先重置翅膀部件到默认姿态避免叠加残留，再写入采样旋转。
	 */
	private static void applyWingsAnimation(LivingEntity entity, PlayerModel<?> model, float limbSwingAmount, float ageInTicks) {
		BedrockAnimation wings = firstPresent(animationsFor(entity), isFlyingState(entity, limbSwingAmount) ? "wings_flying" : "wings_idle");
		if (wings == null) {
			return;
		}
		// 须经 animationTime 循环取模，否则超过动画长度后采样恒为末帧（翅膀不动）
		float time = animationTime(wings, ageInTicks / LOOP_TIME_DIVISOR);
		for (String boneName : wings.bones.keySet()) {
			if (isCoreBone(boneName)) {
				continue;
			}
			ModelPart part = findChild(model.body, boneName);
			if (part == null) {
				part = findChild(model.head, boneName);
			}
			if (part == null) {
				continue;
			}
			part.getAllParts().forEach(ModelPart::resetPose);
			addRotation(part, sampleBone(wings, boneName, time, 0.0F, 0.0F, ChannelKind.ROTATION), 1.0F);
		}
	}

	/**
	 * 姿态烘焙形态（animateCoreBones=false，如月蛾）：
	 * 全部部件还原到 Blockbench 烘焙姿态（resetPose），再按状态叠加附加动画——
	 * 飞行用 wings_flying、其余用 wings_idle；行走时 moth_walk 的腿部摆动按 limbSwingAmount 叠加。
	 * 尾部（tail_idle/tail_walk）由 FeralFormRenderer.applyTailAnimation 在 setupAnim 之后另行处理。
	 */
	private static void applyBakedPoseExtras(LivingEntity entity, PlayerModel<?> model, float limbSwing, float limbSwingAmount, float ageInTicks) {
		// 动画文件有关键帧的骨骼（腿/翅膀/尾）用自定义动画，无关关键帧的骨骼（手臂/头）保留原版动画：
		// 先抓取原版 setupAnim 刚算出的手臂挥动与头部旋转，还原烘焙姿态后再写回
		float headXRot = model.head.xRot, headYRot = model.head.yRot, headZRot = model.head.zRot;
		float rArmX = model.rightArm.xRot, rArmY = model.rightArm.yRot, rArmZ = model.rightArm.zRot;
		float lArmX = model.leftArm.xRot, lArmY = model.leftArm.yRot, lArmZ = model.leftArm.zRot;
		resetAllPartsToBaked(model);
		model.head.xRot = headXRot;
		model.head.yRot = headYRot;
		model.head.zRot = headZRot;
		model.rightArm.xRot = rArmX;
		model.rightArm.yRot = rArmY;
		model.rightArm.zRot = rArmZ;
		model.leftArm.xRot = lArmX;
		model.leftArm.yRot = lArmY;
		model.leftArm.zRot = lArmZ;
		Map<String, BedrockAnimation> anims = animationsFor(entity);
		boolean flying = isFlyingState(entity, limbSwingAmount);
		BedrockAnimation wings = firstPresent(anims, flying ? "wings_flying" : "wings_idle");
		if (wings != null) {
			// 须经 animationTime 循环取模，否则超过动画长度后采样恒为末帧（翅膀不动）
			float time = animationTime(wings, ageInTicks / LOOP_TIME_DIVISOR);
			for (String boneName : wings.bones.keySet()) {
				if (isCoreBone(boneName)) {
					continue;
				}
				ModelPart part = findChild(model.body, boneName);
				if (part == null) {
					part = findChild(model.head, boneName);
				}
				if (part == null) {
					continue;
				}
				float[] rotation = sampleBone(wings, boneName, time, 0.0F, 0.0F, ChannelKind.ROTATION);
				addRotation(part, rotation, 1.0F);
			}
		}
		BedrockAnimation legWalk = firstPresent(anims, "moth_walk");
		if (legWalk != null && limbSwingAmount > 0.01F) {
			// 原版 animateWalk 相位换算：limbSwing * 0.03331 秒，须经 animationTime 循环取模，
			// 否则 limbSwing 超过动画长度后关键帧采样恒为末帧（腿不动）
			float time = animationTime(legWalk, limbSwing * 0.03331F);
			for (String boneName : new String[] {"right_leg", "left_leg"}) {
				float[] rotation = sampleBone(legWalk, boneName, time, 0.0F, 0.0F, ChannelKind.ROTATION);
				if (rotation != null) {
					addRotation(partFor(model, boneName), rotation, limbSwingAmount);
				}
			}
		}
	}

	/** 全部核心部件（含子树）还原到初始烘焙姿态 */
	private static void resetAllPartsToBaked(PlayerModel<?> model) {
		model.head.getAllParts().forEach(ModelPart::resetPose);
		model.body.getAllParts().forEach(ModelPart::resetPose);
		model.rightArm.getAllParts().forEach(ModelPart::resetPose);
		model.leftArm.getAllParts().forEach(ModelPart::resetPose);
		model.rightLeg.getAllParts().forEach(ModelPart::resetPose);
		model.leftLeg.getAllParts().forEach(ModelPart::resetPose);
	}

	/** 附加旋转叠加（度 → 弧度，amplitude 用于按摆幅缩放） */
	private static void addRotation(ModelPart part, float[] degrees, float amplitude) {
		if (degrees == null) {
			return;
		}
		part.xRot += degreesToRadians(degrees[0] * amplitude);
		part.yRot += degreesToRadians(degrees[1] * amplitude);
		part.zRot += degreesToRadians(degrees[2] * amplitude);
	}

	public static void applyBodyRenderTransform(LivingEntity entity, PoseStack poseStack, float ageInTicks) {
		if (!isFeral(entity)) {
			return;
		}
		// 石像状态冻结关键帧推进
		ageInTicks = effectiveAge(entity, ageInTicks);
		var form = mcr.murmol.feral.FeralFormManager.getForm(entity);
		Map<String, BedrockAnimation> loadedAnimations = animationsFor(entity);
		SelectedAnimation selectedAnimation = selectAnimation(loadedAnimations, entity, entity.walkAnimation.position(), entity.walkAnimation.speed(), ageInTicks);
		// body 根骨骼通道可选：姿态烘焙形态（月蛾）动画文件无 feral_* 动画，selectAnimation 返回 null，
		// 但基准偏移仍须无条件施加，否则包装模型丢失旧骨骼烘焙的定位
		float[] scale = null;
		float[] position = null;
		float[] rotation = null;
		if (selectedAnimation != null) {
			AnimationTransition transition = transitionFor(entity, selectedAnimation, ageInTicks);
			float time = selectedAnimation.animation.time(selectedAnimation.seconds);
			scale = blendedScale(transition, "body", time, entity.getXRot(), entity.getYRot(), ageInTicks);
			position = blendedPosition(transition, "body", time, entity.getXRot(), entity.getYRot(), ageInTicks);
			rotation = blendedRotation(transition, "body", time, entity.getXRot(), entity.getYRot(), ageInTicks);
		}
		// 基准偏移施加在 setupRotations 的 Y 轴向上空间（二级翻转之前）：
		//  - 保留原版 PlayerModel（test）：原 AstralCruse 校准值 y+1/z±0
		//  - 包装模型 + 核心骨骼驱动（乘黄/狰/落鸿/青苔兽/狛犬）：动画 body 静息 [0,-13,-6]，
		//    baseY=-bodyYOffset、baseZ=+1 后静息净值 -13/-5，复刻旧骨骼烘焙（向下13/向前5 模型像素）
		//  - 包装模型 + 姿态烘焙（月蛾）：无 body 通道，直接取旧烘焙常量 -(13+bodyYOffset)/-5
		boolean vanillaPlayerModel = form.getBodyLayer() == null;
		float baseY;
		float baseZ;
		if (vanillaPlayerModel) {
			baseY = VANILLA_BODY_Y_OFFSET;
			baseZ = 0.0F;
		} else if (form.animateCoreBones()) {
			baseY = -form.getBodyYOffset();
			baseZ = 1.0F;
		} else {
			baseY = -WRAPPED_MODEL_BAKE_Y - form.getBodyYOffset();
			baseZ = WRAPPED_MODEL_BAKE_Z;
		}
		float entryAlpha = feralEntryAlpha(entity, ageInTicks);
		if (scale != null) {
			poseStack.scale(lerp(1.0F, scale[0], entryAlpha), lerp(1.0F, scale[1], entryAlpha), lerp(1.0F, scale[2], entryAlpha));
		}
		float bodyX = (position == null ? 0.0F : position[0]) * entryAlpha;
		float bodyY = ((position == null ? 0.0F : position[1]) + baseY
				+ (isSneakingForRender(entity) ? CROUCH_RENDER_Y_DELTA : 0.0F)) * entryAlpha;
		float bodyZ = ((position == null ? 0.0F : position[2]) + baseZ) * entryAlpha;
		// 像素换算只含二级翻转系数 0.938，不含形态尺寸：调用方（renderHumanoid）与原版
		// LivingEntityRenderer 均已在 setupRotations 之外先施加 entity.getScale()，
		// 身体模型与原版图层（盔甲层）处于同一缩放空间。若在此再乘尺寸，两条管线会按
		// s 与 s² 发散，导致狰（1.5x）/落鸿（0.75x）等尺寸形态头盔错位
		float pixelScale = vanillaPlayerModel ? 0.0625F : 0.0625F * WRAPPED_MODEL_SPACE_SCALE;
		poseStack.translate(-bodyX * pixelScale, bodyY * pixelScale + 0.75F, bodyZ * pixelScale);
		if (rotation != null) {
			poseStack.mulPose(Axis.ZP.rotationDegrees(rotation[2] * entryAlpha));
			poseStack.mulPose(Axis.YP.rotationDegrees(-rotation[1] * entryAlpha));
			poseStack.mulPose(Axis.XP.rotationDegrees(-rotation[0] * entryAlpha));
		}
		poseStack.translate(0.0F, -0.75F, 0.0F);
	}

	public static void applyTorsoLayerTransform(LivingEntity entity, PoseStack poseStack, float ageInTicks) {
		if (!isFeral(entity)) {
			return;
		}
		// 石像状态冻结关键帧推进
		ageInTicks = effectiveAge(entity, ageInTicks);
		Map<String, BedrockAnimation> loadedAnimations = animationsFor(entity);
		SelectedAnimation selectedAnimation = selectAnimation(loadedAnimations, entity, entity.walkAnimation.position(), entity.walkAnimation.speed(), ageInTicks);
		if (selectedAnimation == null) {
			return;
		}
		AnimationTransition transition = transitionFor(entity, selectedAnimation, ageInTicks);
		float time = selectedAnimation.animation.time(selectedAnimation.seconds);
		float[] position = blendedPosition(transition, "torso", time, entity.getXRot(), entity.getYRot(), ageInTicks);
		float[] rotation = blendedRotation(transition, "torso", time, entity.getXRot(), entity.getYRot(), ageInTicks);
		if (position == null && rotation == null) {
			return;
		}
		if (position != null) {
			poseStack.translate(position[0] * 0.0625F, position[1] * 0.0625F, position[2] * 0.0625F);
		}
		if (rotation != null) {
			poseStack.mulPose(Axis.ZP.rotationDegrees(rotation[2]));
			poseStack.mulPose(Axis.YP.rotationDegrees(rotation[1]));
			poseStack.mulPose(Axis.XP.rotationDegrees(rotation[0]));
		}
	}

	public static void applyItemTransform(LivingEntity entity, HumanoidArm arm, PoseStack poseStack) {
		if (!isFeral(entity)) {
			return;
		}
		Map<String, BedrockAnimation> loadedAnimations = animationsFor(entity);
		// 石像状态冻结：物品动画时间与身体共用冻结时钟
		float frozenAge = effectiveAge(entity, entity.tickCount);
		SelectedAnimation selectedAnimation = selectAnimation(loadedAnimations, entity, entity.walkAnimation.position(), entity.walkAnimation.speed(), frozenAge);
		if (selectedAnimation == null) {
			return;
		}
		AnimationTransition transition = transitionFor(entity, selectedAnimation, frozenAge);
		String boneName = arm == HumanoidArm.LEFT ? "left_item" : "right_item";
		float time = selectedAnimation.animation.time(selectedAnimation.seconds);
		float[] scale = blendedScale(transition, boneName, time, entity.getXRot(), entity.getYRot(), frozenAge);
		float[] position = blendedPosition(transition, boneName, time, entity.getXRot(), entity.getYRot(), frozenAge);
		float[] rotation = blendedRotation(transition, boneName, time, entity.getXRot(), entity.getYRot(), frozenAge);
		if (scale == null && position == null && rotation == null) {
			return;
		}
		if (scale != null) {
			poseStack.scale(scale[0], scale[1], scale[2]);
		}
		if (position != null) {
			poseStack.translate(-position[0] * 0.0625F, -position[2] * 0.0625F, position[1] * 0.0625F);
		}
		if (rotation != null) {
			poseStack.mulPose(Axis.ZP.rotationDegrees(rotation[1]));
			poseStack.mulPose(Axis.YP.rotationDegrees(-rotation[2]));
			poseStack.mulPose(Axis.XP.rotationDegrees(-rotation[0]));
		}
	}

	public static void applyMouthItemTransform(LivingEntity entity, PoseStack poseStack) {
		if (!isFeral(entity)) {
			return;
		}
		Map<String, BedrockAnimation> loadedAnimations = animationsFor(entity);
		BedrockAnimation animation = firstPresent(loadedAnimations, "mouth_item", "feral_mouth_item");
		if (animation == null) {
			return;
		}
		// 石像状态冻结：嘴部物品动画与身体共用冻结时钟
		float time = animation.time(effectiveAge(entity, entity.tickCount) / LOOP_TIME_DIVISOR);
		float[] scale = sampleBone(animation, "mouth_item", time, entity.getXRot(), entity.getYRot(), ChannelKind.SCALE);
		float[] position = sampleBone(animation, "mouth_item", time, entity.getXRot(), entity.getYRot(), ChannelKind.POSITION);
		float[] rotation = sampleBone(animation, "mouth_item", time, entity.getXRot(), entity.getYRot(), ChannelKind.ROTATION);
		if (scale != null) {
			poseStack.scale(scale[0], scale[1], scale[2]);
		}
		if (position != null) {
			poseStack.translate(-position[0] * 0.0625F, -position[2] * 0.0625F, position[1] * 0.0625F);
		}
		if (rotation != null) {
			poseStack.mulPose(Axis.ZP.rotationDegrees(rotation[1]));
			poseStack.mulPose(Axis.YP.rotationDegrees(-rotation[2]));
			poseStack.mulPose(Axis.XP.rotationDegrees(-rotation[0]));
		}
	}

	/** 取形态动画文件中指定名字的第一个动画（供尾部等附加动画使用） */
	public static BedrockAnimation animationOf(FeralForm form, String... names) {
		ResourceLocation file = form.getAnimationFile();
		Map<String, BedrockAnimation> loaded = file == null ? animations() : animationsForFile(file);
		return firstPresent(loaded, names);
	}

	/** 动画在 seconds 处的（循环折算）时间 */
	public static float animationTime(BedrockAnimation animation, float seconds) {
		return animation.time(seconds);
	}

	/** 动画包含的全部骨骼名 */
	public static java.util.Set<String> boneNames(BedrockAnimation animation) {
		return animation.bones().keySet();
	}

	/** 采样附加动画某骨骼的旋转（度），无该骨骼或旋转通道返回 null */
	public static float[] sampleExtraRotation(BedrockAnimation animation, String boneName, float time) {
		return sampleBone(animation, boneName, time, 0.0F, 0.0F, ChannelKind.ROTATION);
	}

	/** 采样附加动画某骨骼的位移（模型单位），无该骨骼或位移通道返回 null */
	public static float[] sampleExtraPosition(BedrockAnimation animation, String boneName, float time) {
		return sampleBone(animation, boneName, time, 0.0F, 0.0F, ChannelKind.POSITION);
	}

	/** 在部件子树中按名查找骨骼（供尾部等附加动画使用） */
	public static ModelPart findBone(ModelPart part, String name) {
		return findChild(part, name);
	}

	public static boolean shouldRenderItemInMouth(LivingEntity entity, HumanoidArm arm, ItemStack itemStack) {
		// 石像状态：直接隐藏手持/叼着的物品
		if (FeralFormManager.isInStatue(entity)) {
			return false;
		}
		// 纯鱼形（文鳐）不叼嘴：物品绑定到模型的 right_item/left_item 骨骼（鱼身对应位置）
		mcr.murmol.feral.FeralForm form = FeralFormManager.getForm(entity);
		if (form.getWholeModelLayer() != null || form == mcr.murmol.feral.FeralForms.WENYAO) {
			return false;
		}
		// 客户端配置 feralItemsAllInMouth：所有手持物品（含工具、副手）统一叼在嘴部
		boolean allInMouth = mcr.murmol.MurmolModConfig.FERAL_ITEMS_ALL_IN_MOUTH.get();
		// 月蛾形态默认不叼嘴（手臂保留原版动画），但统一嘴部配置开启时按配置走
		if (!allInMouth && FeralFormManager.getForm(entity) == mcr.murmol.feral.FeralForms.SILKMOTH) {
			return false;
		}
		if (allInMouth)
			return isFeral(entity) && !itemStack.isEmpty();
		return isFeral(entity) && arm == HumanoidArm.RIGHT && !itemStack.isEmpty() && !isToolLikeItem(itemStack.getItem());
	}

	private static boolean isToolLikeItem(Item item) {
		return item instanceof TieredItem
				|| item instanceof BlockItem
				|| item instanceof DiggerItem
				|| item instanceof SwordItem
				|| item instanceof BowItem
				|| item instanceof CrossbowItem
				|| item instanceof TridentItem
				|| item instanceof ShieldItem;
	}

	/**
	 * 石像状态下的冻结时钟：狛犬石化后关键帧不再推进（最多再播 TRANSITION_TICKS tick 让过渡完成），
	 * 退出石像自动恢复推进。所有动画采样路径（本体/身体变换/躯干层/尾部）都应改用本方法返回的 age。
	 */
	public static float effectiveAge(LivingEntity entity, float ageInTicks) {
		if (!FeralFormManager.isInStatue(entity)) {
			STATUE_FROZEN_AGES.remove(entity);
			return ageInTicks;
		}
		Float frozen = STATUE_FROZEN_AGES.get(entity);
		if (frozen == null || ageInTicks < frozen) {
			STATUE_FROZEN_AGES.put(entity, ageInTicks);
			return ageInTicks;
		}
		return frozen + Math.min(ageInTicks - frozen, TRANSITION_TICKS);
	}

	private static boolean isFeral(LivingEntity entity) {
		return FeralFormManager.getForm(entity).isFeral();
	}

	public static boolean shouldAnimate(LivingEntity entity) {
		return shouldAnimate(entity, Float.NEGATIVE_INFINITY);
	}

	/**
	 * 带 age 的观测入口：age 必须单调推进才参与人类/形态渲染流记录。
	 * 第一人称手臂渲染以 ageInTicks=0 调用 setupAnim，会被哨兵值与单调过滤挡在观测之外。
	 */
	public static boolean shouldAnimate(LivingEntity entity, float ageInTicks) {
		boolean feral = isFeral(entity);
		FeralActivation activation = ACTIVATIONS.computeIfAbsent(entity, ignored -> new FeralActivation());
		if (!feral) {
			activation.wasFeral = false;
			activation.entryStartAge = Float.NEGATIVE_INFINITY;
			if (ageInTicks > activation.lastHumanSeenAge) {
				// 人类形态连续渲染段：上一观测为形态（或段已失效）时开启新段
				if (!activation.humanStreak || activation.lastSeenFeral) {
					activation.humanStreakStart = ageInTicks;
				}
				activation.humanStreak = true;
				activation.lastHumanSeenAge = ageInTicks;
			}
		}
		if (ageInTicks > activation.lastSeenAge) {
			activation.lastSeenAge = ageInTicks;
			activation.lastSeenFeral = feral;
		}
		return feral;
	}

	private static boolean isSneakingForRender(LivingEntity entity) {
		return entity.isCrouching() || entity.isShiftKeyDown();
	}

	private static float feralEntryAlpha(LivingEntity entity, float ageInTicks) {
		FeralActivation activation = ACTIVATIONS.computeIfAbsent(entity, ignored -> new FeralActivation());
		if (!activation.wasFeral) {
			// 仅在真正的人类→形态转变瞬间播放入场过渡：该实体曾以形态渲染过（everFeral），
			// 此前以人类形态连续渲染了至少 5 tick（排除单帧数据同步抖动），
			// 且距最后一帧人类渲染 ≤2 tick（排除进服初次渲染、切回第三人称等渲染恢复场景）
			boolean realTransform = activation.everFeral
					&& activation.humanStreak
					&& ageInTicks >= activation.humanStreakStart
					&& ageInTicks - activation.humanStreakStart >= 5.0F
					&& ageInTicks >= activation.lastHumanSeenAge
					&& ageInTicks - activation.lastHumanSeenAge <= 2.0F;
			activation.entryStartAge = realTransform ? ageInTicks : ageInTicks - FERAL_ENTRY_TRANSITION_TICKS;
			activation.everFeral = true;
		}
		activation.wasFeral = true;
		return Math.clamp((ageInTicks - activation.entryStartAge) / FERAL_ENTRY_TRANSITION_TICKS, 0.0F, 1.0F);
	}

	private static SelectedAnimation selectAnimation(Map<String, BedrockAnimation> loadedAnimations, LivingEntity entity, float limbSwing, float limbSwingAmount, float ageInTicks) {
		AnimationState state = animationStateForTick(entity, limbSwingAmount);
		BedrockAnimation animation = animationForState(loadedAnimations, state);
		if (animation == null && state == AnimationState.RUN) {
			animation = animationForState(loadedAnimations, AnimationState.WALK);
		}
		if (animation == null) {
			animation = animationForState(loadedAnimations, AnimationState.IDLE);
		}
		return animation == null ? null : new SelectedAnimation(state, animation, secondsForState(entity, state, ageInTicks));
	}

	private static AnimationState animationStateForTick(LivingEntity entity, float limbSwingAmount) {
		AnimationTickSelection selection = TICK_SELECTIONS.computeIfAbsent(entity, ignored -> new AnimationTickSelection());
		if (selection.tick != entity.tickCount) {
			selection.tick = entity.tickCount;
			// 传入上一 tick 状态用于迟滞判定，避免 limbSwingAmount 在阈值附近徘徊导致动画来回抖动
			selection.state = animationState(entity, limbSwingAmount, selection.state);
		}
		return selection.state;
	}

	private static AnimationTransition transitionFor(LivingEntity entity, SelectedAnimation selectedAnimation, float ageInTicks) {
		AnimationTransition transition = TRANSITIONS.computeIfAbsent(entity, ignored -> new AnimationTransition());
		if (transition.animation == null) {
			transition.state = selectedAnimation.state;
			transition.animation = selectedAnimation.animation;
			transition.lastSeconds = selectedAnimation.seconds;
			transition.transitionTicks = TRANSITION_TICKS;
			transition.transitionStartAge = ageInTicks - TRANSITION_TICKS;
			return transition;
		}
		if (transition.state != selectedAnimation.state || transition.animation != selectedAnimation.animation) {
			AnimationState previousState = transition.state;
			transition.previousAnimation = transition.animation;
			transition.previousSeconds = transition.lastSeconds;
			transition.transitionTicks = transitionTicksFor(previousState, selectedAnimation.state);
			transition.transitionStartAge = ageInTicks;
			transition.state = selectedAnimation.state;
			transition.animation = selectedAnimation.animation;
		}
		transition.lastSeconds = selectedAnimation.seconds;
		return transition;
	}

	private static float[] blendedRotation(AnimationTransition transition, String boneName, float currentTime, float headPitch, float netHeadYaw, float ageInTicks) {
		return blendedVector(transition, boneName, currentTime, headPitch, netHeadYaw, ageInTicks, ChannelKind.ROTATION);
	}

	private static float[] blendedPosition(AnimationTransition transition, String boneName, float currentTime, float headPitch, float netHeadYaw, float ageInTicks) {
		return blendedVector(transition, boneName, currentTime, headPitch, netHeadYaw, ageInTicks, ChannelKind.POSITION);
	}

	private static float[] blendedScale(AnimationTransition transition, String boneName, float currentTime, float headPitch, float netHeadYaw, float ageInTicks) {
		return blendedVector(transition, boneName, currentTime, headPitch, netHeadYaw, ageInTicks, ChannelKind.SCALE);
	}

	private static float[] blendedVector(AnimationTransition transition, String boneName, float currentTime, float headPitch, float netHeadYaw, float ageInTicks, ChannelKind kind) {
		float[] current = sampleBone(transition.animation, boneName, currentTime, headPitch, netHeadYaw, kind);
		if (transition.previousAnimation == null) {
			return current;
		}
		float alpha = transitionAlpha(transition, ageInTicks);
		if (alpha >= 1.0F) {
			transition.previousAnimation = null;
			return current;
		}
		float previousTime = transition.previousAnimation.time(transition.previousSeconds);
		float[] previous = sampleBone(transition.previousAnimation, boneName, previousTime, headPitch, netHeadYaw, kind);
		if (previous == null && current == null) {
			return null;
		}
		float[] defaultValue = kind == ChannelKind.SCALE ? new float[]{1.0F, 1.0F, 1.0F} : new float[]{0.0F, 0.0F, 0.0F};
		return blend(previous == null ? defaultValue : previous, current == null ? defaultValue : current, alpha);
	}

	private static float[] sampleBone(BedrockAnimation animation, String boneName, float time, float headPitch, float netHeadYaw, ChannelKind kind) {
		BoneAnimation bone = animation.bones.get(boneName);
		if (bone == null) {
			return null;
		}
		return switch (kind) {
			case ROTATION -> bone.rotationAt(time, headPitch, netHeadYaw);
			case POSITION -> bone.positionAt(time, headPitch, netHeadYaw);
			case SCALE -> bone.scaleAt(time, headPitch, netHeadYaw);
		};
	}

	private static float transitionAlpha(AnimationTransition transition, float ageInTicks) {
		return Math.clamp((ageInTicks - transition.transitionStartAge) / Math.max(transition.transitionTicks, 0.001F), 0.0F, 1.0F);
	}

	private static float transitionTicksFor(AnimationState from, AnimationState to) {
		return isOneShotState(from) || isOneShotState(to) ? ONE_SHOT_TRANSITION_TICKS : TRANSITION_TICKS;
	}

	private static float[] blend(float[] start, float[] end, float progress) {
		return new float[]{lerp(start[0], end[0], progress), lerp(start[1], end[1], progress), lerp(start[2], end[2], progress)};
	}

	private static AnimationState animationState(LivingEntity entity, float limbSwingAmount, AnimationState previous) {
		// 狛犬石像状态：固定使用潜行待机动画（雕塑姿态）
		if (FeralFormManager.isInStatue(entity)) {
			return AnimationState.SNEAK_IDLE;
		}
		// 坐在载具上（矿车/船等）：使用潜行待机动画作为坐姿
		if (entity.isPassenger()) {
			return AnimationState.SNEAK_IDLE;
		}
		if (entity.getPose() == Pose.SLEEPING) {
			return AnimationState.SLEEP;
		}
		if (entity.swinging) {
			return AnimationState.DIG;
		}
		if (entity.getAttackAnim(1.0F) > 0.0F) {
			return AnimationState.ATTACK;
		}
		if (entity.isFallFlying()) {
			return AnimationState.ELYTRA_FLY;
		}
		if (entity instanceof Player player && player.getAbilities().flying) {
			return AnimationState.FLY;
		}
		if (entity.isSwimming()) {
			return AnimationState.SWIM;
		}
		if (!entity.onGround()) {
			// 悬停飞行形态（如蚕蛾）滞空时视作飞行姿态；
			// 鞘翅规则模式下滑翔已由上方 isFallFlying 判为 ELYTRA_FLY，未展开时保留跳跃/下落姿态
			if (FeralFormManager.getForm(entity).canHoverFlight() && !FeralFormManager.useElytraFlight(entity)) {
				return AnimationState.FLY;
			}
			return entity.getDeltaMovement().y < -0.08D ? AnimationState.FALL : AnimationState.JUMP;
		}
		// 行走判定带迟滞：起走阈值高（0.02）、停走阈值低（0.004），防止边界抖动；
		// 水平速度判定（骤停场景）保持不变
		boolean wasWalking = previous == AnimationState.WALK || previous == AnimationState.RUN
				|| previous == AnimationState.SNEAK_WALK;
		boolean moving = isMovingHorizontally(entity) || limbSwingAmount > (wasWalking ? 0.004F : 0.02F);
		if (entity.isCrouching()) {
			return moving ? AnimationState.SNEAK_WALK : AnimationState.SNEAK_IDLE;
		}
		if (moving) {
			return entity.isSprinting() ? AnimationState.RUN : AnimationState.WALK;
		}
		return AnimationState.IDLE;
	}

	private static boolean isMovingHorizontally(LivingEntity entity) {
		Vec3 movement = entity.getDeltaMovement();
		return movement.x * movement.x + movement.z * movement.z > HORIZONTAL_MOVE_THRESHOLD_SQR;
	}

	private static BedrockAnimation animationForState(Map<String, BedrockAnimation> loadedAnimations, AnimationState state) {
		return switch (state) {
			case IDLE -> firstPresent(loadedAnimations, "feral_idle", "idle");
			case WALK -> firstPresent(loadedAnimations, "feral_walk", "feral.walk", "walk");
			case RUN -> firstPresent(loadedAnimations, "feral_run", "run");
			case JUMP -> firstPresent(loadedAnimations, "feral_jump", "jump");
			case FALL -> firstPresent(loadedAnimations, "feral_fall", "fall");
			case SWIM -> firstPresent(loadedAnimations, "feral_swim", "swim");
			case ELYTRA_FLY -> firstPresent(loadedAnimations, "feral_elytra_fly", "elytra_fly", "fall_flying");
			case FLY -> firstPresent(loadedAnimations, "feral_fly", "fly");
			case SLEEP -> firstPresent(loadedAnimations, "feral_sleep", "sleep");
			case ATTACK -> firstPresent(loadedAnimations, "feral_attack", "attack");
			case DIG -> firstPresent(loadedAnimations, "feral_dig", "dig", "attack");
			case SNEAK_IDLE -> firstPresent(loadedAnimations, "feral_sneak_idle", "sneak_idle");
			case SNEAK_WALK -> firstPresent(loadedAnimations, "feral_sneak_walk", "sneak_walk");
		};
	}

	private static BedrockAnimation firstPresent(Map<String, BedrockAnimation> loadedAnimations, String... names) {
		for (String name : names) {
			BedrockAnimation animation = loadedAnimations.get(name);
			if (animation != null) {
				return animation;
			}
		}
		return null;
	}

	private static float secondsForState(LivingEntity entity, AnimationState state, float ageInTicks) {
		AnimationPlaybackClock clock = PLAYBACK_CLOCKS.computeIfAbsent(entity, ignored -> new AnimationPlaybackClock());
		if (clock.state != state) {
			clock.state = state;
			clock.stateStartAge = ageInTicks;
		}
		return isOneShotState(state) ? (ageInTicks - clock.stateStartAge) / LOOP_TIME_DIVISOR : ageInTicks / LOOP_TIME_DIVISOR;
	}

	private static boolean isOneShotState(AnimationState state) {
		return state == AnimationState.ATTACK || state == AnimationState.DIG;
	}

	private static Map<String, BedrockAnimation> animations() {
		if (animations != null) {
			return animations;
		}
		animations = animationsForFile(ANIMATION_FILE);
		return animations;
	}

	private static Map<String, BedrockAnimation> animationsForFile(ResourceLocation file) {
		return ANIMATION_FILES.computeIfAbsent(file, location -> {
			Map<String, BedrockAnimation> loaded = new HashMap<>();
			try {
				Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(location);
				if (resource.isPresent()) {
					try (InputStreamReader reader = new InputStreamReader(resource.get().open(), StandardCharsets.UTF_8)) {
						JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
						JsonObject animationRoot = root.getAsJsonObject("animations");
						for (Map.Entry<String, JsonElement> entry : animationRoot.entrySet()) {
							loaded.put(entry.getKey(), BedrockAnimation.read(entry.getKey(), entry.getValue().getAsJsonObject()));
						}
					}
				}
			} catch (Exception exception) {
				mcr.murmol.MurmolMod.LOGGER.error("Failed to load feral player animation {}", location, exception);
			}
			return loaded;
		});
	}

	private static void resetPlayerParts(PlayerModel<?> model) {
		model.rightLeg.setPos(-1.9F, 12.0F, 0.0F);
		model.leftLeg.setPos(1.9F, 12.0F, 0.0F);
		model.rightArm.x = -5.0F;
		model.leftArm.x = 5.0F;
		model.rightArm.z = 0.0F;
		model.leftArm.z = 0.0F;
		model.head.setPos(0.0F, 0.0F, 0.0F);
		model.body.setPos(0.0F, 0.0F, 0.0F);
		model.head.xRot = 0.0F;
		model.head.yRot = 0.0F;
		model.head.zRot = 0.0F;
		model.body.xRot = 0.0F;
		model.body.yRot = 0.0F;
		model.body.zRot = 0.0F;
		model.rightArm.xRot = 0.0F;
		model.rightArm.yRot = 0.0F;
		model.rightArm.zRot = 0.0F;
		model.leftArm.xRot = 0.0F;
		model.leftArm.yRot = 0.0F;
		model.leftArm.zRot = 0.0F;
		model.rightLeg.xRot = 0.0F;
		model.rightLeg.yRot = 0.0F;
		model.rightLeg.zRot = 0.0F;
		model.leftLeg.xRot = 0.0F;
		model.leftLeg.yRot = 0.0F;
		model.leftLeg.zRot = 0.0F;
		model.rightLeg.z = 0.1F;
		model.leftLeg.z = 0.1F;
		model.head.y = 0.0F;
		model.head.xScale = ModelPart.DEFAULT_SCALE;
		model.head.yScale = ModelPart.DEFAULT_SCALE;
		model.head.zScale = ModelPart.DEFAULT_SCALE;
		model.body.xScale = ModelPart.DEFAULT_SCALE;
		model.body.yScale = ModelPart.DEFAULT_SCALE;
		model.body.zScale = ModelPart.DEFAULT_SCALE;
		model.rightArm.xScale = ModelPart.DEFAULT_SCALE;
		model.rightArm.yScale = ModelPart.DEFAULT_SCALE;
		model.rightArm.zScale = ModelPart.DEFAULT_SCALE;
		model.leftArm.xScale = ModelPart.DEFAULT_SCALE;
		model.leftArm.yScale = ModelPart.DEFAULT_SCALE;
		model.leftArm.zScale = ModelPart.DEFAULT_SCALE;
		model.rightLeg.xScale = ModelPart.DEFAULT_SCALE;
		model.rightLeg.yScale = ModelPart.DEFAULT_SCALE;
		model.rightLeg.zScale = ModelPart.DEFAULT_SCALE;
		model.leftLeg.xScale = ModelPart.DEFAULT_SCALE;
		model.leftLeg.yScale = ModelPart.DEFAULT_SCALE;
		model.leftLeg.zScale = ModelPart.DEFAULT_SCALE;
	}

	private static void applyPosition(ModelPart part, float[] position) {
		part.x += position[0];
		part.y -= position[1];
		part.z += position[2];
	}

	private static void applyHeadLook(PlayerModel<?> model, float headPitch, float netHeadYaw) {
		model.head.xRot += degreesToRadians(headPitch);
		model.head.yRot += degreesToRadians(netHeadYaw);
	}

	/** 采样动画中六大骨骼与持物骨骼之外的附加骨骼（如蚕蛾翅膀），在模型子树中按名查找后应用旋转 */
	private static void applyExtraBones(PlayerModel<?> model, BedrockAnimation animation, float time, float headPitch, float netHeadYaw) {
		for (Map.Entry<String, BoneAnimation> entry : animation.bones.entrySet()) {
			String boneName = entry.getKey();
			if (isCoreBone(boneName)) {
				continue;
			}
			ModelPart part = findChild(model.body, boneName);
			if (part == null) {
				part = findChild(model.head, boneName);
			}
			if (part == null) {
				continue;
			}
			float[] rotation = sampleBone(animation, boneName, time, headPitch, netHeadYaw, ChannelKind.ROTATION);
			if (rotation != null) {
				part.xRot = degreesToRadians(rotation[0]);
				part.yRot = degreesToRadians(rotation[1]);
				part.zRot = degreesToRadians(rotation[2]);
			}
		}
	}

	private static boolean isCoreBone(String name) {
		for (String core : PLAYER_BONES) {
			if (core.equals(name)) {
				return true;
			}
		}
		return "mouth_item".equals(name) || "right_item".equals(name) || "left_item".equals(name);
	}

	/** ModelPart.children 为 private，按项目惯例用反射读取（缓存 Field） */
	private static java.lang.reflect.Field childrenField;

	/** 在部件子树中按名称递归查找子骨骼，找不到返回 null（原版模型无附加骨骼，自然跳过） */
	private static ModelPart findChild(ModelPart part, String name) {
		if (part.hasChild(name)) {
			return part.getChild(name);
		}
		try {
			if (childrenField == null) {
				childrenField = ModelPart.class.getDeclaredField("children");
				childrenField.setAccessible(true);
			}
			@SuppressWarnings("unchecked")
			Map<String, ModelPart> children = (Map<String, ModelPart>) childrenField.get(part);
			for (ModelPart child : children.values()) {
				ModelPart found = findChild(child, name);
				if (found != null) {
					return found;
				}
			}
		} catch (ReflectiveOperationException ignored) {
		}
		return null;
	}

	private static ModelPart partFor(PlayerModel<?> model, String bedrockBone) {
		return switch (bedrockBone) {
			case "head" -> model.head;
			case "torso" -> model.body;
			case "right_arm" -> model.rightArm;
			case "left_arm" -> model.leftArm;
			case "right_leg" -> model.rightLeg;
			case "left_leg" -> model.leftLeg;
			default -> throw new IllegalArgumentException("Unsupported player animation bone: " + bedrockBone);
		};
	}

	private static void copyOuterParts(PlayerModel<?> model) {
		model.hat.copyFrom(model.head);
		model.jacket.copyFrom(model.body);
		model.rightSleeve.copyFrom(model.rightArm);
		model.leftSleeve.copyFrom(model.leftArm);
		model.rightPants.copyFrom(model.rightLeg);
		model.leftPants.copyFrom(model.leftLeg);
	}

	private static float degreesToRadians(float degrees) {
		return degrees * ((float) Math.PI / 180.0F);
	}

	private enum AnimationState {
		IDLE,
		WALK,
		RUN,
		JUMP,
		FALL,
		SWIM,
		ELYTRA_FLY,
		FLY,
		SLEEP,
		ATTACK,
		DIG,
		SNEAK_IDLE,
		SNEAK_WALK
	}

	private enum ChannelKind {
		ROTATION,
		POSITION,
		SCALE
	}

	private static final class AnimationTransition {
		private AnimationState state;
		private BedrockAnimation animation;
		private BedrockAnimation previousAnimation;
		private float previousSeconds;
		private float transitionStartAge;
		private float transitionTicks;
		private float lastSeconds;
	}

	private static final class AnimationPlaybackClock {
		private AnimationState state;
		private float stateStartAge;
	}

	private static final class AnimationTickSelection {
		private int tick = Integer.MIN_VALUE;
		private AnimationState state = AnimationState.IDLE;
	}

	private static final class FeralActivation {
		private boolean wasFeral;
		/** 该实体是否曾经历人类→形态的转变（用于区分真变形与初次渲染即处于形态） */
		private boolean everFeral;
		private float entryStartAge = Float.NEGATIVE_INFINITY;
		/** 渲染流观测：最近一次人类形态渲染 age（单调过滤后） */
		private float lastHumanSeenAge = Float.NEGATIVE_INFINITY;
		/** 当前人类形态连续渲染段的起始 age */
		private float humanStreakStart = Float.NEGATIVE_INFINITY;
		private boolean humanStreak;
		/** 最近一次观测（任意形态）的 age 与结果 */
		private float lastSeenAge = Float.NEGATIVE_INFINITY;
		private boolean lastSeenFeral;
	}

	private record PlayerPose(PartPose head, PartPose body, PartPose rightArm, PartPose leftArm, PartPose rightLeg, PartPose leftLeg) {
		private static PlayerPose capture(PlayerModel<?> model) {
			return new PlayerPose(
					PartPose.capture(model.head),
					PartPose.capture(model.body),
					PartPose.capture(model.rightArm),
					PartPose.capture(model.leftArm),
					PartPose.capture(model.rightLeg),
					PartPose.capture(model.leftLeg));
		}

		private void blendInto(PlayerModel<?> model, float alpha) {
			head.blendInto(model.head, alpha);
			body.blendInto(model.body, alpha);
			rightArm.blendInto(model.rightArm, alpha);
			leftArm.blendInto(model.leftArm, alpha);
			rightLeg.blendInto(model.rightLeg, alpha);
			leftLeg.blendInto(model.leftLeg, alpha);
		}
	}

	private record PartPose(float x, float y, float z, float xRot, float yRot, float zRot, float xScale, float yScale, float zScale) {
		private static PartPose capture(ModelPart part) {
			return new PartPose(part.x, part.y, part.z, part.xRot, part.yRot, part.zRot, part.xScale, part.yScale, part.zScale);
		}

		private void blendInto(ModelPart part, float alpha) {
			part.x = lerp(x, part.x, alpha);
			part.y = lerp(y, part.y, alpha);
			part.z = lerp(z, part.z, alpha);
			part.xRot = lerp(xRot, part.xRot, alpha);
			part.yRot = lerp(yRot, part.yRot, alpha);
			part.zRot = lerp(zRot, part.zRot, alpha);
			part.xScale = lerp(xScale, part.xScale, alpha);
			part.yScale = lerp(yScale, part.yScale, alpha);
			part.zScale = lerp(zScale, part.zScale, alpha);
		}
	}

	private record SelectedAnimation(AnimationState state, BedrockAnimation animation, float seconds) {
	}

	public record BedrockAnimation(String name, boolean loop, float length, Map<String, BoneAnimation> bones) {
		static BedrockAnimation read(String name, JsonObject json) {
			boolean loop = json.has("loop") ? json.get("loop").getAsBoolean() : shouldLoopByDefault(name);
			float length = json.has("animation_length") ? json.get("animation_length").getAsFloat() : 1.0F;
			Map<String, BoneAnimation> bones = new HashMap<>();
			JsonObject boneRoot = json.getAsJsonObject("bones");
			if (boneRoot != null) {
				for (Map.Entry<String, JsonElement> entry : boneRoot.entrySet()) {
					bones.put(entry.getKey(), BoneAnimation.read(entry.getValue().getAsJsonObject()));
				}
			}
			return new BedrockAnimation(name, loop, length, bones);
		}

		private static boolean shouldLoopByDefault(String name) {
			return name.endsWith("_idle") || name.endsWith("_walk") || name.endsWith("_run") || name.endsWith("_swim") || name.endsWith("_elytra_fly") || name.endsWith(".walk");
		}

		float time(float seconds) {
			if (length <= 0.0F) {
				return 0.0F;
			}
			return loop ? seconds % length : Math.min(seconds, length);
		}
	}

	private record BoneAnimation(Channel rotation, Channel position, Channel scale) {
		static BoneAnimation read(JsonObject json) {
			return new BoneAnimation(Channel.read(json.get("rotation")), Channel.read(json.get("position")), Channel.read(json.get("scale")));
		}

		float[] rotationAt(float time, float headPitch, float netHeadYaw) {
			return rotation == null ? null : rotation.valueAt(time, headPitch, netHeadYaw);
		}

		float[] positionAt(float time, float headPitch, float netHeadYaw) {
			return position == null ? null : position.valueAt(time, headPitch, netHeadYaw);
		}

		float[] scaleAt(float time, float headPitch, float netHeadYaw) {
			return scale == null ? null : scale.valueAt(time, headPitch, netHeadYaw);
		}
	}

	private static final class Channel {
		private final Map<Float, FrameValue> frames;

		private Channel(Map<Float, FrameValue> frames) {
			this.frames = frames;
		}

		static Channel read(JsonElement element) {
			if (element == null || element.isJsonNull()) {
				return null;
			}
			Map<Float, FrameValue> frames = new HashMap<>();
			if (element.isJsonArray()) {
				frames.put(0.0F, FrameValue.read(element));
			} else {
				JsonObject object = element.getAsJsonObject();
				for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
					frames.put(Float.parseFloat(entry.getKey()), FrameValue.read(entry.getValue()));
				}
			}
			return new Channel(frames);
		}

		float[] valueAt(float time, float headPitch, float netHeadYaw) {
			float beforeTime = Float.NEGATIVE_INFINITY;
			float afterTime = Float.POSITIVE_INFINITY;
			for (float frameTime : frames.keySet()) {
				if (frameTime <= time && frameTime > beforeTime) {
					beforeTime = frameTime;
				}
				if (frameTime >= time && frameTime < afterTime) {
					afterTime = frameTime;
				}
			}
			if (beforeTime == Float.NEGATIVE_INFINITY) {
				beforeTime = afterTime;
			}
			if (afterTime == Float.POSITIVE_INFINITY) {
				afterTime = beforeTime;
			}
			float[] before = frames.get(beforeTime).resolve(headPitch, netHeadYaw);
			float[] after = frames.get(afterTime).resolve(headPitch, netHeadYaw);
			if (beforeTime == afterTime) {
				return before;
			}
			float progress = (time - beforeTime) / (afterTime - beforeTime);
			return new float[]{lerp(before[0], after[0], progress), lerp(before[1], after[1], progress), lerp(before[2], after[2], progress)};
		}
	}

	private record FrameValue(JsonArray raw) {
		static FrameValue read(JsonElement raw) {
			// 兼容 Blockbench 导出的 {"post": [...], "lerp_mode": "..."} 帧格式（lerp_mode 忽略，按线性插值处理）
			if (raw != null && raw.isJsonObject()) {
				JsonObject object = raw.getAsJsonObject();
				if (object.has("post")) {
					return new FrameValue(object.getAsJsonArray("post"));
				}
			}
			return new FrameValue(raw.getAsJsonArray());
		}

		float[] resolve(float headPitch, float netHeadYaw) {
			return new float[]{resolve(raw.get(0), headPitch, netHeadYaw), resolve(raw.get(1), headPitch, netHeadYaw), resolve(raw.get(2), headPitch, netHeadYaw)};
		}

		private static float resolve(JsonElement value, float headPitch, float netHeadYaw) {
			if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
				return evaluate(value.getAsString(), headPitch, netHeadYaw);
			}
			return value.getAsFloat();
		}
	}

	private static float evaluate(String expression, float headPitch, float netHeadYaw) {
		String prepared = expression.replace("query.head_x_rotation", Float.toString(headPitch)).replace("query.head_y_rotation", Float.toString(netHeadYaw)).replace("query.body_y_rotation", "0").replace(" ", "");
		float result = 0.0F;
		int sign = 1;
		StringBuilder number = new StringBuilder();
		for (int i = 0; i <= prepared.length(); i++) {
			char ch = i < prepared.length() ? prepared.charAt(i) : '+';
			if ((ch == '+' || ch == '-') && number.length() > 0 && !isExponentSign(number)) {
				result += sign * parseExpressionNumber(number.toString());
				number.setLength(0);
				sign = ch == '-' ? -1 : 1;
			} else if (ch == '-' && number.length() == 0) {
				sign = -1;
			} else if (ch != '+') {
				number.append(ch);
			}
		}
		return result;
	}

	private static boolean isExponentSign(StringBuilder number) {
		char previous = number.charAt(number.length() - 1);
		return previous == 'e' || previous == 'E';
	}

	private static float parseExpressionNumber(String value) {
		try {
			return Float.parseFloat(value);
		} catch (NumberFormatException ignored) {
			return 0.0F;
		}
	}

	private static float lerp(float start, float end, float progress) {
		return start + (end - start) * progress;
	}
}
