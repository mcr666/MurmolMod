package mcr.murmol.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;

/**
 * Yes Steve Model（YSM）联动（软依赖，仅客户端）。
 *
 * <p>目标：当某一玩家的模型正由 YSM 渲染时，本项目（MurmolMod）不再渲染自己的模型
 * （兽形身体、第一人称兽手、文鳐整体替换模型），由 YSM 全权接管该玩家外观，
 * 避免两模组同时替换玩家渲染器造成的冲突/重复渲染/强转崩溃。
 *
 * <p>实现要点：YSM 2.6.x（NeoForge 1.21.1）发布版做了代码混淆，具体类名不可依赖，
 * 但其稳定根包 {@code com.elfmcys.yesstevemodel} 不变，因此以「活动渲染器类所属包」
 * 判断是否由 YSM 渲染。未安装 YSM 时恒返回 false，对本项目零影响。
 */
public final class YsmCompat {

	private static final String YSM_MODID = "yes_steve_model";
	/** YSM 发布版的稳定根包（类名被混淆、包名不变） */
	private static final String YSM_PACKAGE = "com.elfmcys.yesstevemodel";

	private YsmCompat() {
	}

	/** 是否安装了 YSM（软依赖探测）。 */
	public static boolean isAvailable() {
		return ModList.get() != null && ModList.get().isLoaded(YSM_MODID);
	}

	/** 该玩家当前的活动渲染器是否来自 YSM。 */
	public static boolean isYsmRendering(Player player) {
		if (!isAvailable() || player == null) {
			return false;
		}
		try {
			EntityRenderer<?> renderer = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player);
			return isYsmRenderer(renderer);
		} catch (Throwable t) {
			return false;
		}
	}

	/** 指定渲染器实例是否来自 YSM（按稳定根包判断，兼容混淆）。 */
	public static boolean isYsmRenderer(EntityRenderer<?> renderer) {
		return renderer != null && renderer.getClass().getName().startsWith(YSM_PACKAGE + ".");
	}
}
