package mcr.murmol.feral.client;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.api.distmarker.Dist;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;

import mcr.murmol.client.model.ChenhuangModel;
import mcr.murmol.client.model.LeafModel;
import mcr.murmol.client.model.LuohongModel;
import mcr.murmol.client.model.ModelCHtail;
import mcr.murmol.client.model.Modelfurtals;
import mcr.murmol.client.model.Modelleaftail;
import mcr.murmol.client.model.SilkmothModel;
import mcr.murmol.client.model.KomainuModel;

/**
 * 客户端模型持有器。负责注册形态相关模型层、烘焙身体模型（包装为 PlayerModel）和尾巴模型。
 * 替代原 MurmolModHumanoidModels + MurmolModAnimatedModels 中形态相关部分。
 */
@EventBusSubscriber(Dist.CLIENT)
public class FeralFormModels {

	private static final Map<ResourceLocation, PlayerModel> BODY_MODELS = new HashMap<>();
	/** body 模型的包装根骨骼（与 BODY_MODELS 同键；供客户端假玩家等直接取根，不依赖 root()） */
	private static final Map<ResourceLocation, ModelPart> BODY_ROOTS = new HashMap<>();
	private static final Map<ResourceLocation, EntityModel<?>> TAIL_MODELS = new HashMap<>();
	/** 不进包装模型的附加骨骼（如月蛾 biped_* 腿），由 FeralFormRenderer 额外渲染与驱动动画 */
	private static final Map<ResourceLocation, Map<String, ModelPart>> EXTRA_PARTS = new HashMap<>();
	/** 文鳐整体替换渲染器（Changed 式渲染器偷换），按玩家皮肤型号缓存 */
	private static net.minecraft.client.renderer.entity.EntityRendererProvider.Context RENDER_CONTEXT;
	private static WenyaoPlayerRenderer WIDE_RENDERER;
	private static WenyaoPlayerRenderer SLIM_RENDERER;

	/** 玩家皮肤是否为 slim（Alex）型号 */
	public static boolean isSlim(net.minecraft.client.player.AbstractClientPlayer player) {
		return player.getSkin().model() == net.minecraft.client.resources.PlayerSkin.Model.SLIM;
	}

	/** 获取文鳐专属玩家渲染器（渲染器偷换用） */
	public static WenyaoPlayerRenderer getWenyaoRenderer(boolean slim) {
		WenyaoPlayerRenderer renderer = slim ? SLIM_RENDERER : WIDE_RENDERER;
		if (renderer == null && RENDER_CONTEXT != null) {
			renderer = new WenyaoPlayerRenderer(RENDER_CONTEXT, slim);
			if (slim)
				SLIM_RENDERER = renderer;
			else
				WIDE_RENDERER = renderer;
		}
		return renderer;
	}
	/** 整体替换模型（如文鳐纯鱼形）的根骨骼，按层位置存放 */
	private static final Map<ResourceLocation, ModelPart> WHOLE_PARTS = new HashMap<>();

	@SubscribeEvent
	public static void registerLayerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
		event.registerLayerDefinition(LuohongModel.LAYER_LOCATION, LuohongModel::createBodyLayer);
		event.registerLayerDefinition(ChenhuangModel.LAYER_LOCATION, ChenhuangModel::createBodyLayer);
		event.registerLayerDefinition(LeafModel.LAYER_LOCATION, LeafModel::createBodyLayer);
		event.registerLayerDefinition(Modelfurtals.LAYER_LOCATION, Modelfurtals::createBodyLayer);
		event.registerLayerDefinition(ModelCHtail.LAYER_LOCATION, ModelCHtail::createBodyLayer);
		event.registerLayerDefinition(Modelleaftail.LAYER_LOCATION, Modelleaftail::createBodyLayer);
		event.registerLayerDefinition(SilkmothModel.LAYER_LOCATION, SilkmothModel::createBodyLayer);
		event.registerLayerDefinition(KomainuModel.LAYER_LOCATION, KomainuModel::createBodyLayer);
		event.registerLayerDefinition(mcr.murmol.client.model.WenYaoModel.LAYER_LOCATION, mcr.murmol.client.model.WenYaoModel::createBodyLayer);
		event.registerLayerDefinition(mcr.murmol.client.model.FerociousModel.LAYER_LOCATION, mcr.murmol.client.model.FerociousModel::createBodyLayer);
		event.registerLayerDefinition(mcr.murmol.client.model.DarkFuryModel.LAYER_LOCATION, mcr.murmol.client.model.DarkFuryModel::createBodyLayer);
		event.registerLayerDefinition(mcr.murmol.client.model.RustWeaselModel.LAYER_LOCATION, mcr.murmol.client.model.RustWeaselModel::createBodyLayer);
	}

	@SubscribeEvent
	public static void bakeModels(EntityRenderersEvent.AddLayers event) {
		RENDER_CONTEXT = event.getContext();
		bakeBodyModel(event, "spring_flower", LuohongModel.class);
		bakeBodyModel(event, "chen_huang", ChenhuangModel.class);
		bakeBodyModel(event, "moss_beast", LeafModel.class);
		bakeBodyModel(event, "silkmoth", SilkmothModel.class);
		bakeBodyModel(event, "komainu", KomainuModel.class);
		bakeBodyModel(event, "ferocious", mcr.murmol.client.model.FerociousModel.class);
		bakeBodyModel(event, "dark_fury", mcr.murmol.client.model.DarkFuryModel.class);
		bakeBodyModel(event, "rust_weasel", mcr.murmol.client.model.RustWeaselModel.class);
		bakeBodyModel(event, "wen_yao", mcr.murmol.client.model.WenYaoModel.class);

		bakeTailModel(event, "spring_flower_tail", Modelfurtals.class);
		bakeTailModel(event, "chen_huang_tail", ModelCHtail.class);
		bakeTailModel(event, "moss_beast_tail", Modelleaftail.class);
	}

	/** 烘焙整体替换模型（如文鳐纯鱼形）的根骨骼，不做 PlayerModel 包装 */
	private static void bakeWholeModel(EntityRenderersEvent.AddLayers event, String layerName) {
		try {
			var layer = new net.minecraft.client.model.geom.ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("murmol", layerName), "main");
			var root = event.getEntityModels().bakeLayer(layer);
			WHOLE_PARTS.put(ResourceLocation.fromNamespaceAndPath("murmol", layerName), root);
		} catch (Exception e) {
			throw new RuntimeException("Failed to bake whole model: " + layerName, e);
		}
	}

	/** 整体替换模型的根骨骼（如文鳐鱼模型）；非整体替换形态返回 null */
	public static ModelPart getWholeModelPart(ResourceLocation layer) {
		return WHOLE_PARTS.get(layer);
	}

	private static ModelPart getModelField(Object instance, String name) throws Exception {
		var f = instance.getClass().getDeclaredField(name);
		f.setAccessible(true);
		return (ModelPart) f.get(instance);
	}

	private static void bakeBodyModel(EntityRenderersEvent.AddLayers event, String layerName, Class<?> modelClass) {
		try {
			var layer = new net.minecraft.client.model.geom.ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("murmol", layerName), "main");
			var root = event.getEntityModels().bakeLayer(layer);
			// 通过反射创建模型实例，提取 head/torso/left_arm 等部件包装为 PlayerModel
			var ctor = modelClass.getConstructor(ModelPart.class);
			var temp = ctor.newInstance(root);
			ModelPart head = getModelField(temp, "head");
			ModelPart torso = getModelField(temp, "torso");
			ModelPart leftArm = getModelField(temp, "left_arm");
			ModelPart rightArm = getModelField(temp, "right_arm");
			ModelPart leftLeg = getModelField(temp, "left_leg");
			ModelPart rightLeg = getModelField(temp, "right_leg");

			var wrapper = new ModelPart(Collections.emptyList(),
				Map.ofEntries(Map.entry("hat", new ModelPart(Collections.emptyList(), Collections.emptyMap())),
						Map.entry("head", head), Map.entry("body", torso),
						Map.entry("left_arm", leftArm), Map.entry("right_arm", rightArm),
						Map.entry("left_leg", leftLeg), Map.entry("right_leg", rightLeg),
						Map.entry("left_sleeve", new ModelPart(Collections.emptyList(), Collections.emptyMap())),
						Map.entry("right_sleeve", new ModelPart(Collections.emptyList(), Collections.emptyMap())),
						Map.entry("left_pants", new ModelPart(Collections.emptyList(), Collections.emptyMap())),
						Map.entry("right_pants", new ModelPart(Collections.emptyList(), Collections.emptyMap())),
						Map.entry("jacket", new ModelPart(Collections.emptyList(), Collections.emptyMap())),
						Map.entry("cloak", new ModelPart(Collections.emptyList(), Collections.emptyMap())),
						Map.entry("ear", new ModelPart(Collections.emptyList(), Collections.emptyMap()))));
		BODY_ROOTS.put(ResourceLocation.fromNamespaceAndPath("murmol", layerName), wrapper);
		BODY_MODELS.put(ResourceLocation.fromNamespaceAndPath("murmol", layerName), new PlayerModel(wrapper, false));
		// 提取根 body 下的 biped_* 附加骨骼（存在才记录），不加入包装模型，由渲染器额外渲染
		Map<String, ModelPart> extras = new HashMap<>();
		try {
			ModelPart rootBody = root.getChild("body");
			for (String name : new String[] {"biped_left_leg", "biped_right_leg", "biped_left_arm", "biped_right_arm"}) {
				extras.put(name, rootBody.getChild(name));
			}
		} catch (Exception ignored) {
			// 模型没有 biped_* 附加骨骼，忽略
		}
		EXTRA_PARTS.put(ResourceLocation.fromNamespaceAndPath("murmol", layerName), extras);
		} catch (Exception e) {
			throw new RuntimeException("Failed to bake body model: " + layerName, e);
		}
	}

	private static void bakeTailModel(EntityRenderersEvent.AddLayers event, String layerName, Class<?> modelClass) {
		try {
			var layer = new net.minecraft.client.model.geom.ModelLayerLocation(ResourceLocation.fromNamespaceAndPath("murmol", layerName), "main");
			var root = event.getEntityModels().bakeLayer(layer);
			var ctor = modelClass.getConstructor(ModelPart.class);
			TAIL_MODELS.put(ResourceLocation.fromNamespaceAndPath("murmol", layerName), (EntityModel<?>) ctor.newInstance(root));
		} catch (Exception e) {
			throw new RuntimeException("Failed to bake tail model: " + layerName, e);
		}
	}

	public static PlayerModel getBodyModel(ResourceLocation layer) {
		return BODY_MODELS.get(layer);
	}

	/** body 模型的包装根骨骼（new ModelPart(...) 直建的 wrapper，root() 不可用，必须走此方法） */
	public static ModelPart getBodyRoot(ResourceLocation layer) {
		return BODY_ROOTS.get(layer);
	}

	/** 诊断：已烘焙 body 模型的键集合 */
	public static java.util.Set<ResourceLocation> bakedKeys() {
		return BODY_MODELS.keySet();
	}

	/** 该形态不进包装模型的附加骨骼（biped_* 等），按键名查找；无则返回空 Map */
	public static Map<String, ModelPart> getExtraBodyParts(ResourceLocation layer) {
		return EXTRA_PARTS.getOrDefault(layer, Collections.emptyMap());
	}

	public static EntityModel<?> getTailModel(ResourceLocation layer) {
		return TAIL_MODELS.get(layer);
	}
}
